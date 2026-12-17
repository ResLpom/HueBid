package com.huebid.backend.account.service;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SoDienThoaiDangNhapTest {
    private static final List<String> EXPECTED =
            List.of("0912345678", "84912345678", "+84912345678");

    @Test void canonicalPhone() {
        assertEquals(EXPECTED, SoDienThoaiDangNhap.lookupVariants("0912345678"));
    }
    @Test void countryCodeAndSpaces() {
        assertEquals(EXPECTED, SoDienThoaiDangNhap.lookupVariants("+84 912 345 678"));
    }
    @Test void internationalWithoutPlus() {
        assertEquals(EXPECTED, SoDienThoaiDangNhap.lookupVariants("84912345678"));
    }
    @Test void punctuation() {
        assertEquals(EXPECTED, SoDienThoaiDangNhap.lookupVariants("(0912)-345.678"));
    }
    @Test void rejectInvalidIdentifier() {
        assertTrue(SoDienThoaiDangNhap.lookupVariants("123456").isEmpty());
        assertTrue(SoDienThoaiDangNhap.lookupVariants("admin@example.com").isEmpty());
        assertTrue(SoDienThoaiDangNhap.lookupVariants(null).isEmpty());
    }
}
