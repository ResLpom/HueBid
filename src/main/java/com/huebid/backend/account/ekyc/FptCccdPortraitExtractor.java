package com.huebid.backend.account.ekyc;

import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;

import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

/**
 * Gets a reference portrait directly from the user's SERVER-OWNED ID image.
 * FPT OCR's face=1 option returns a short-lived vendor URL. Never proxy a user URL.
 * HTTPS, restricted hostname, no redirect, bounded response size (SSRF defense).
 */
@Component
public class FptCccdPortraitExtractor {
    private static final int MAX_PORTRAIT = 5 * 1024 * 1024;
    private final HttpClient httpClient;
    private final RestClient ocrClient;

    public FptCccdPortraitExtractor() {
        httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .followRedirects(HttpClient.Redirect.NEVER).build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
        factory.setReadTimeout(Duration.ofSeconds(25));
        ocrClient = RestClient.builder().baseUrl("https://api.fpt.ai")
                .requestFactory(factory).build();
    }

    public byte[] extract(String apiKey, byte[] front) {
        if (front == null || front.length == 0 || front.length > MAX_PORTRAIT) {
            throw new EkycProviderUnavailableException();
        }
        MultiValueMap<String, Object> form = new LinkedMultiValueMap<>();
        boolean png = front.length >= 4 && (front[0] & 0xff) == 0x89;
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(png ? MediaType.IMAGE_PNG : MediaType.IMAGE_JPEG);
        form.add("image", new HttpEntity<>(new ByteArrayResource(front) {
            @Override public String getFilename() { return png ? "document.png" : "document.jpg"; }
        }, headers));
        form.add("face", "1");
        try {
            Map<?, ?> response = ocrClient.post().uri("/vision/idr/vnm/")
                    .header("api-key", apiKey)
                    .contentType(MediaType.MULTIPART_FORM_DATA)
                    .body(form).retrieve().body(Map.class);
            if (response == null || !"0".equals(String.valueOf(response.get("errorCode")))) {
                throw new EkycProviderUnavailableException();
            }
            Object rows = response.get("data");
            if (!(rows instanceof List<?> list) || list.isEmpty() || !(list.get(0) instanceof Map<?, ?> row)) {
                throw new EkycProviderUnavailableException();
            }
            Object link = row.get("face");
            if (!(link instanceof String text) || text.isBlank()) {
                throw new EkycProviderUnavailableException();
            }
            return downloadVendorPortrait(text);
        } catch (EkycProviderUnavailableException ex) {
            throw ex;
        } catch (Exception ex) {
            // Do not include FPT response or temporary portrait URL in logs/errors.
            throw new EkycProviderUnavailableException();
        }
    }

    public static boolean isAllowedPortraitUrl(URI uri) {
        if (uri == null || !"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null
                || uri.getUserInfo() != null || uri.getPort() != -1 && uri.getPort() != 443) return false;
        String host = uri.getHost().toLowerCase(java.util.Locale.ROOT);
        return host.equals("fpt.ai") || host.endsWith(".fpt.ai");
    }

    private byte[] downloadVendorPortrait(String link) throws Exception {
        URI uri = URI.create(link);
        if (!isAllowedPortraitUrl(uri)) throw new EkycProviderUnavailableException();
        HttpRequest request = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(12)).GET().build();
        HttpResponse<InputStream> result = httpClient.send(request, HttpResponse.BodyHandlers.ofInputStream());
        try (InputStream input = result.body()) {
            if (result.statusCode() != 200) throw new EkycProviderUnavailableException();
            byte[] bytes = input.readNBytes(MAX_PORTRAIT + 1);
            if (bytes.length < 32 || bytes.length > MAX_PORTRAIT) throw new EkycProviderUnavailableException();
            boolean png = bytes.length >= 8 && (bytes[0] & 0xff) == 0x89
                    && bytes[1] == 'P' && bytes[2] == 'N' && bytes[3] == 'G';
            boolean jpeg = (bytes[0] & 0xff) == 0xff && (bytes[1] & 0xff) == 0xd8;
            if (!png && !jpeg) throw new EkycProviderUnavailableException();
            return bytes;
        }
    }
}
