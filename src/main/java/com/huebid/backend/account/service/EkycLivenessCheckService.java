package com.huebid.backend.account.service;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.Semaphore;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.multipart.MultipartFile;

import com.huebid.backend.account.dto.EkycLivenessResultResponse;
import com.huebid.backend.account.ekyc.EkycProviderUnavailableException;
import com.huebid.backend.account.ekyc.FptCccdPortraitExtractor;
import com.huebid.backend.account.ekyc.FptLivenessResponseParser;
import com.huebid.backend.account.entity.NguoiDung;
import com.huebid.backend.account.entity.TrangThaiEkyc;
import com.huebid.backend.account.entity.TrangThaiTaiKhoan;
import com.huebid.backend.account.entity.XacMinhEkyc;
import com.huebid.backend.account.exception.LoginException;
import com.huebid.backend.account.repository.NguoiDungRepository;
import com.huebid.backend.account.repository.XacMinhEkycRepository;
import com.huebid.backend.common.exception.BusinessException;

/**
 * Stage E2A: server-side vendor diagnostic only, with NO state mutation.
 * FPT Check v3 may determine live/match; this endpoint DOES NOT issue an
 * EkycVerificationProvider.FaceEvidence or unlock the submit endpoint.
 * Production needs a replay-resistant user+draft-bound capture session.
 */
@Service
public class EkycLivenessCheckService {
    private static final long MAX_VIDEO_BYTES = 10L * 1024L * 1024L;
    private static final Semaphore CONCURRENT_CHECKS = new Semaphore(2);
    private final NguoiDungRepository users;
    private final XacMinhEkycRepository ekycs;
    private final EkycPrivateImageReader privateImages;
    private final FptCccdPortraitExtractor portraits;
    private final String apiKey;
    private final RestClient fpt;

    public EkycLivenessCheckService(NguoiDungRepository users,
                                    XacMinhEkycRepository ekycs,
                                    EkycPrivateImageReader privateImages,
                                    FptCccdPortraitExtractor portraits,
                                    @Value("${HUEBID_FPT_API_KEY:}") String apiKey) {
        this.users = users;
        this.ekycs = ekycs;
        this.privateImages = privateImages;
        this.portraits = portraits;
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5))
                .followRedirects(HttpClient.Redirect.NEVER).build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(client);
        factory.setReadTimeout(Duration.ofSeconds(40));
        this.fpt = RestClient.builder().baseUrl("https://api.fpt.ai")
                .requestFactory(factory).build();
    }

    public EkycLivenessResultResponse check(Long userId, MultipartFile video) {
        if (apiKey.isBlank()) throw new EkycProviderUnavailableException();
        if (video == null || video.isEmpty() || video.getSize() > MAX_VIDEO_BYTES) {
            throw new BusinessException("Video phai co dung luong 1 byte den toi da 10 MB");
        }
        byte[] videoBytes;
        try {
            videoBytes = video.getBytes();
        } catch (java.io.IOException ex) {
            throw new BusinessException("Khong the doc video khuon mat");
        }
        // ISO Base Media File Format 'ftyp' signature; vendor validates codec,
        // duration, FPS, resolution, and whether it actually depicts a live face.
        if (videoBytes.length < 12 || videoBytes.length > MAX_VIDEO_BYTES
                || videoBytes[4] != 'f' || videoBytes[5] != 't'
                || videoBytes[6] != 'y' || videoBytes[7] != 'p') {
            throw new BusinessException("Video phai la MP4 hop le (toi da 10 MB)");
        }
        NguoiDung user = users.findById(userId)
                .orElseThrow(() -> new LoginException(HttpStatus.UNAUTHORIZED, "Khong tim thay tai khoan"));
        if (user.getTrangThaiTaiKhoan() != TrangThaiTaiKhoan.PENDING_EKYC) {
            throw new LoginException(HttpStatus.FORBIDDEN, "Tai khoan khong du dieu kien eKYC");
        }
        XacMinhEkyc draft = ekycs.findFirstByMaNguoiDungOrderByNgayTaoDesc(userId)
                .orElseThrow(() -> new BusinessException("Can tao ho so eKYC truoc"));
        if (draft.getTrangThai() != TrangThaiEkyc.PENDING_EKYC
                || draft.getAnhMatTruocCccd() == null || draft.getAnhMatSauCccd() == null) {
            throw new BusinessException("Can tai du CCCD va ho so phai dang cho xac minh");
        }
        if (!CONCURRENT_CHECKS.tryAcquire()) {
            throw new BusinessException("He thong dang xu ly kiem tra khuon mat; vui long thu lai");
        }
        try {
            // Reference image is derived by vendor OCR from user's already-uploaded
            // private document, NOT an image or link supplied in this HTTP request.
            byte[] front = privateImages.read(userId, draft.getAnhMatTruocCccd());
            byte[] facePortrait = portraits.extract(apiKey, front);
            Map<?, ?> raw = callFpt(videoBytes, facePortrait);
            return FptLivenessResponseParser.parse(raw);
        } catch (EkycProviderUnavailableException | BusinessException ex) {
            throw ex;
        } catch (Exception ex) {
            // Deliberately suppress vendor error bodies and PII.
            throw new EkycProviderUnavailableException();
        } finally {
            CONCURRENT_CHECKS.release();
        }
    }

    private Map<?, ?> callFpt(byte[] video, byte[] facePortrait) {
        MultiValueMap<String, Object> form = new LinkedMultiValueMap<>();
        HttpHeaders videoHeaders = new HttpHeaders();
        videoHeaders.setContentType(MediaType.parseMediaType("video/mp4"));
        form.add("video", new HttpEntity<>(new ByteArrayResource(video) {
            @Override public String getFilename() { return "capture.mp4"; }
        }, videoHeaders));
        HttpHeaders imageHeaders = new HttpHeaders();
        boolean png = (facePortrait[0] & 0xff) == 0x89;
        imageHeaders.setContentType(png ? MediaType.IMAGE_PNG : MediaType.IMAGE_JPEG);
        form.add("cmnd", new HttpEntity<>(new ByteArrayResource(facePortrait) {
            @Override public String getFilename() { return png ? "face.png" : "face.jpg"; }
        }, imageHeaders));
        Map<?, ?> response = fpt.post().uri("/vision/ekyc/liveness")
                .header("api-key", apiKey)
                .contentType(MediaType.MULTIPART_FORM_DATA)
                .body(form).retrieve().body(Map.class);
        if (response == null) throw new EkycProviderUnavailableException();
        return response;
    }
}
