package com.huebid.backend.product.tracking;

import java.util.Set;

public final class PrdSellerTrackingRules {
    private PrdSellerTrackingRules() {}

    private static final Set<String> STATUSES = Set.of(
            "DRAFT", "PENDING_REVIEW", "NEED_SUPPLEMENT", "APPROVED", "REJECTED");

    public static String filter(String raw) {
        if (raw == null || raw.isBlank() || "ALL".equalsIgnoreCase(raw.trim())) return null;
        String status = raw.trim().toUpperCase(java.util.Locale.ROOT);
        if (!STATUSES.contains(status))
            throw new IllegalArgumentException("Trang thai khong hop le");
        return status;
    }

    public static void page(int page, int size) {
        if (page < 0 || page > 100000 || size < 1 || size > 50)
            throw new IllegalArgumentException("page: 0..100000; size: 1..50");
    }

    public static String title(String action) {
        return switch (action) {
            case "REQUEST_SUPPLEMENT" -> "Yeu cau bo sung ho so tai san";
            case "APPROVE" -> "Tai san da duoc phe duyet";
            case "REJECT" -> "Yeu cau dau gia bi tu choi";
            default -> throw new IllegalArgumentException("Ma hanh dong khong hop le");
        };
    }
}
