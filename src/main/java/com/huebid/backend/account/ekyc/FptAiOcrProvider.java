package com.huebid.backend.account.ekyc;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.http.client.JdkClientHttpRequestFactory;

import com.huebid.backend.common.exception.BusinessException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Stage 01.09E1: real FPT.AI OCR adapter, without a simulated liveness verdict.
 * Official API: POST https://api.fpt.ai/vision/idr/vnm/ (multipart 'image').
 *
 * This Bean is only selected with active profile 'ekyc-provider'.
 * The C2 fallback Bean is selected otherwise.
 */
@Component
@Profile("ekyc-provider")
public class FptAiOcrProvider implements EkycVerificationProvider {
    private static final int MAX_IMAGE_BYTES = 5 * 1024 * 1024;
    private static final Logger log = LoggerFactory.getLogger(FptAiOcrProvider.class);
    private final String apiKey;
    private final RestClient http;

    public FptAiOcrProvider(@Value("${HUEBID_FPT_API_KEY:}") String apiKey) {
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        log.info("HueBid FPT OCR provider ACTIVE; API key configured: {}", !this.apiKey.isBlank());
        HttpClient client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(client);
        factory.setReadTimeout(Duration.ofSeconds(20));
        this.http = RestClient.builder()
                .baseUrl("https://api.fpt.ai") // fixed URL, never controlled by a user
                .requestFactory(factory)
                .build();
    }

    @Override
    public OcrResult readCccd(Long userId, byte[] front, byte[] back) {
        if (apiKey.isBlank()) {
            log.warn("FPT OCR cannot start: API key is missing in the Spring Boot process");
            throw new EkycProviderUnavailableException();
        }
        validateImage(front);
        validateImage(back);
        Map<?, ?> frontData = recognize(front, "front");
        Map<?, ?> backData = recognize(back, "back");
        try {
            return FptOcrResponseParser.parse(frontData, backData);
        } catch (IllegalArgumentException ex) {
            throw new BusinessException(ex.getMessage());
        }
    }

    /** C2 remains fail-closed until the real FPT.AI liveness/face SDK is integrated. */
    @Override
    public FaceSession startFaceSession(Long userId, String documentSha256) {
        throw new EkycProviderUnavailableException();
    }

    @Override
    public FaceEvidence finishFaceSession(Long userId, String documentSha256, String sessionId) {
        throw new EkycProviderUnavailableException();
    }

    private Map<?, ?> recognize(byte[] bytes, String side) {
        MultiValueMap<String, Object> form = new LinkedMultiValueMap<>();
        HttpHeaders fileHeaders = new HttpHeaders();
        boolean png = (bytes[0] & 0xff) == 0x89;
        fileHeaders.setContentType(png ? MediaType.IMAGE_PNG : MediaType.IMAGE_JPEG);
        ByteArrayResource resource = new ByteArrayResource(bytes) {
            @Override public String getFilename() {
                return png ? "document.png" : "document.jpg";
            }
        };
        form.add("image", new HttpEntity<>(resource, fileHeaders));
        try {
            Map<?, ?> response = http.post()
                    .uri("/vision/idr/vnm/")
                    .header("api_key", apiKey)
                    .contentType(MediaType.MULTIPART_FORM_DATA)
                    .body(form)
                    .retrieve()
                    .body(Map.class);
            if (response == null) {
                throw new BusinessException("FPT.AI OCR trả về phản hồi trống");
            }
            return response;
        } catch (RestClientResponseException ex) {
            // Log only the side and numeric HTTP status: vendor body may contain PII.
            log.warn("FPT OCR {} request rejected; HTTP status={}", side, ex.getStatusCode().value());
            throw new EkycProviderUnavailableException();
        } catch (ResourceAccessException ex) {
            // Avoid logging exception messages: they can contain connection/request data.
            log.warn("FPT OCR {} request failed due to network/timeout", side);
            throw new EkycProviderUnavailableException();
        }
    }

    private static void validateImage(byte[] bytes) {
        if (bytes == null || bytes.length < 8 || bytes.length > MAX_IMAGE_BYTES) {
            throw new BusinessException("Ảnh căn cước thiếu hoặc quá 5 MB");
        }
        boolean png = (bytes[0] & 0xff) == 0x89 && bytes[1] == 'P'
                && bytes[2] == 'N' && bytes[3] == 'G';
        boolean jpg = (bytes[0] & 0xff) == 0xff && (bytes[1] & 0xff) == 0xd8;
        if (!png && !jpg) throw new BusinessException("Chỉ chấp nhận ảnh JPG/PNG");
    }
}
