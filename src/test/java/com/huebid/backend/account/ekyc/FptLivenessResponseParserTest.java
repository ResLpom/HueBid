package com.huebid.backend.account.ekyc;

import static org.junit.jupiter.api.Assertions.*;
import java.math.BigDecimal;
import java.net.URI;
import java.util.Map;
import org.junit.jupiter.api.Test;

class FptLivenessResponseParserTest {
    private static Map<String, Object> payload(Object live, Object match, Object score,
                                               Object review, Object fake, String warning) {
        return Map.of("code", "200",
                "liveness", Map.of("code", "200", "is_live", live, "need_to_review", review,
                        "is_deepfake", fake, "warning", warning),
                "face_match", Map.of("code", "200", "isMatch", match,
                        "similarity", score, "warning", "N/A"));
    }

    @Test void passFptButNeverUnlockSubmission() {
        var result = FptLivenessResponseParser.parse(payload("true", "true", "99.97", "false", "false", ""));
        assertTrue(result.datBuocKiemTraFpt());
        assertFalse(result.duDieuKienGuiDuyet());
        assertEquals(new BigDecimal("99.97"), result.diemTuongDong());
    }
    @Test void thresholdExactly80PassesDiagnostic() {
        assertTrue(FptLivenessResponseParser.parse(payload(true, true, 80, false, false, ""))
                .datBuocKiemTraFpt());
    }
    @Test void belowThresholdFails() {
        assertFalse(FptLivenessResponseParser.parse(payload(true, true, "79.99", false, false, ""))
                .datBuocKiemTraFpt());
    }
    @Test void spoofFails() {
        assertFalse(FptLivenessResponseParser.parse(payload(false, true, "99", false, false, ""))
                .datBuocKiemTraFpt());
    }
    @Test void deepfakeFails() {
        assertFalse(FptLivenessResponseParser.parse(payload(true, true, "99", false, true, ""))
                .datBuocKiemTraFpt());
    }
    @Test void unknownDeepfakeIsManualReview() {
        var result = FptLivenessResponseParser.parse(payload(true, true, "99", false, "N/A", ""));
        assertTrue(result.canKiemTraThuCong());
        assertFalse(result.datBuocKiemTraFpt());
    }
    @Test void warningsRequireReview() {
        assertTrue(FptLivenessResponseParser.parse(payload(true, true, "99", false, false,
                "Resolution too low")).canKiemTraThuCong());
    }
    @Test void invalidSimilarityFails() {
        assertFalse(FptLivenessResponseParser.parse(payload(true, true, "N/A", false, false, ""))
                .datBuocKiemTraFpt());
    }
    @Test void providerErrorFails() {
        assertFalse(FptLivenessResponseParser.parse(Map.of("code", "413"))
                .datBuocKiemTraFpt());
    }
    @Test void portraitUrlRejectsLocalHostAndHttp() {
        assertFalse(FptCccdPortraitExtractor.isAllowedPortraitUrl(URI.create("https://127.0.0.1/x")));
        assertFalse(FptCccdPortraitExtractor.isAllowedPortraitUrl(URI.create("http://api.fpt.ai/x")));
        assertFalse(FptCccdPortraitExtractor.isAllowedPortraitUrl(URI.create("https://evil-fpt.ai/x")));
        assertTrue(FptCccdPortraitExtractor.isAllowedPortraitUrl(URI.create("https://api.fpt.ai/x")));
    }
}
