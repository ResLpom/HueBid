package com.huebid.backend.account.ekyc;

import java.math.BigDecimal;
import com.huebid.backend.common.exception.BusinessException;

/** Domain preconditions. Data must originate from the trusted C2 submission flow. */
public final class EkycAdminReviewPolicy {
    private EkycAdminReviewPolicy() { }

    public static void requireApprovalEvidence(String status, String cccd,
                                                String front, String back, String live,
                                                BigDecimal score) {
        if (!"EKYC_REVIEWING".equals(status)) {
            throw new BusinessException("Chi ho so dang cho kiem duyet moi duoc phe duyet");
        }
        if (cccd == null || !cccd.matches("[0-9]{12}")
                || isBlank(front) || isBlank(back) || isBlank(live)
                || score == null || score.compareTo(new BigDecimal("80.00")) < 0
                || score.compareTo(new BigDecimal("100.00")) > 0) {
            throw new BusinessException("Ho so chua du chung cu OCR, liveness va khop khuon mat >= 80");
        }
    }

    public static String validateRejectionReason(String reason) {
        if (reason == null || reason.isBlank()) {
            throw new BusinessException("Can nhap ly do tu choi ho so");
        }
        String normalized = reason.strip();
        if (normalized.length() < 10 || normalized.length() > 500) {
            throw new BusinessException("Ly do tu choi phai tu 10 den 500 ky tu");
        }
        return normalized;
    }

    private static boolean isBlank(String value) { return value == null || value.isBlank(); }
}
