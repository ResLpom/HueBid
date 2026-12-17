package com.huebid.backend.account.service;

import java.util.List;

/** Pure parsing of Vietnamese phone numbers used as LOGIN identifiers.
 * Does not change the registered phone or claim that it has been SMS-verified. */
final class SoDienThoaiDangNhap {
    private SoDienThoaiDangNhap() { }

    static List<String> lookupVariants(String entered) {
        if (entered == null) return List.of();
        // Permit human-readable formatting and the +84 country prefix.
        String compact = entered.strip().replaceAll("[\\s().-]", "");
        String local;
        if (compact.matches("0[0-9]{9}")) {
            local = compact;
        } else if (compact.matches("\\+84[0-9]{9}")) {
            local = "0" + compact.substring(3);
        } else if (compact.matches("84[0-9]{9}")) {
            local = "0" + compact.substring(2);
        } else {
            return List.of();
        }
        String international = "84" + local.substring(1);
        return List.of(local, international, "+" + international);
    }
}
