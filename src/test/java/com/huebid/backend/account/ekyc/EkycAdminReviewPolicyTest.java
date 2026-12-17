package com.huebid.backend.account.ekyc;

import static org.junit.jupiter.api.Assertions.*;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import com.huebid.backend.common.exception.BusinessException;

class EkycAdminReviewPolicyTest {
    private void approve(String status, BigDecimal score, String face) {
        EkycAdminReviewPolicy.requireApprovalEvidence(status, "012345678901",
                "front.png", "back.png", face, score);
    }

    @Test void acceptsTrusted80() {
        assertDoesNotThrow(() -> approve("EKYC_REVIEWING", new BigDecimal("80.00"), "face.png"));
    }
    @Test void rejectsBelow80() {
        assertThrows(BusinessException.class,
                () -> approve("EKYC_REVIEWING", new BigDecimal("79.99"), "face.png"));
    }
    @Test void rejectsMissingFace() {
        assertThrows(BusinessException.class,
                () -> approve("EKYC_REVIEWING", new BigDecimal("92.00"), null));
    }
    @Test void rejectsDraft() {
        assertThrows(BusinessException.class,
                () -> approve("PENDING_EKYC", new BigDecimal("92.00"), "face.png"));
    }
    @Test void rejectsOver100() {
        assertThrows(BusinessException.class,
                () -> approve("EKYC_REVIEWING", new BigDecimal("101.00"), "face.png"));
    }
    @Test void rejectsInvalidCccd() {
        assertThrows(BusinessException.class,
                () -> EkycAdminReviewPolicy.requireApprovalEvidence("EKYC_REVIEWING", "123",
                        "front.png", "back.png", "face.png", new BigDecimal("90.00")));
    }
    @Test void rejectionRequiresSpecificReason() {
        assertThrows(BusinessException.class, () -> EkycAdminReviewPolicy.validateRejectionReason(" "));
        assertThrows(BusinessException.class, () -> EkycAdminReviewPolicy.validateRejectionReason("qua ngan"));
        assertEquals("Anh bi nhoe, can chup lai", EkycAdminReviewPolicy
                .validateRejectionReason("  Anh bi nhoe, can chup lai  "));
    }
}
