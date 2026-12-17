package com.huebid.backend.account.ekyc;

import java.math.BigDecimal;
import java.util.Map;

import com.huebid.backend.account.dto.EkycLivenessResultResponse;

/**
 * Strictly parses the FPT.AI Liveness Check v3 nested response.
 * Never uses a client-provided result; only a server-to-server FPT response.
 * This parser is diagnostic: it never grants approval/submission rights.
 */
public final class FptLivenessResponseParser {
    private static final BigDecimal MIN_SCORE = new BigDecimal("80.00");

    private FptLivenessResponseParser() { }

    public static EkycLivenessResultResponse parse(Map<?, ?> response) {
        if (response == null || !"200".equals(asText(response.get("code")))) {
            return rejected("FPT tu choi xu ly video");
        }
        Object liveObject = response.get("liveness");
        Object faceObject = response.get("face_match");
        if (!(liveObject instanceof Map<?, ?> live) || !(faceObject instanceof Map<?, ?> face)) {
            return rejected("FPT khong tra du du lieu xac minh");
        }
        boolean liveOk = "200".equals(asText(live.get("code"))) && isTrue(live.get("is_live"));
        boolean matchOk = "200".equals(asText(face.get("code"))) && isTrue(face.get("isMatch"));
        BigDecimal score = score(face.get("similarity"));
        boolean reviewRequired = !isFalse(live.get("need_to_review"))
                || !isFalse(live.get("is_deepfake"))
                || isWarning(live.get("warning"))
                || isWarning(face.get("warning"));
        boolean passed = liveOk && matchOk && !reviewRequired && score != null
                && score.compareTo(MIN_SCORE) >= 0;
        String outcome = passed ? "FPT_CHECK_PASSED_NOT_SUBMITTED"
                : reviewRequired ? "REQUIRES_MANUAL_REVIEW" : "FPT_CHECK_FAILED";
        return new EkycLivenessResultResponse(liveOk, matchOk, score, reviewRequired,
                passed, false, outcome);
    }

    private static EkycLivenessResultResponse rejected(String reason) {
        return new EkycLivenessResultResponse(false, false, null, true, false, false, reason);
    }

    private static BigDecimal score(Object value) {
        if (value == null) return null;
        try {
            BigDecimal result = new BigDecimal(asText(value));
            return result.signum() >= 0 && result.compareTo(new BigDecimal("100.00")) <= 0 ? result : null;
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private static boolean isTrue(Object value) { return "true".equalsIgnoreCase(asText(value)); }
    private static boolean isFalse(Object value) { return "false".equalsIgnoreCase(asText(value)); }
    private static String asText(Object value) { return value == null ? "" : value.toString().trim(); }
    private static boolean isWarning(Object value) {
        String text = asText(value);
        return !text.isEmpty() && !"N/A".equalsIgnoreCase(text);
    }
}
