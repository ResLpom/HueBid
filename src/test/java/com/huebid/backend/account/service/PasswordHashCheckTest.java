package com.huebid.backend.account.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Assumptions;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Diagnostic test only. It does not connect to SQL Server and does not change data.
 * Supply the raw password and the BCrypt hash through environment variables.
 */
class PasswordHashCheckTest {

    @Test
    void passwordMustMatchTheHashCopiedFromSqlServer() {
        String rawPassword = System.getenv("HUEBID_TEST_PASSWORD");
        String storedHash = System.getenv("HUEBID_TEST_HASH");

        // Optional local diagnostic: do not fail the full suite when no test credentials were supplied.
        Assumptions.assumeTrue(rawPassword != null && storedHash != null,
                "Skipping BCrypt diagnostic: set HUEBID_TEST_PASSWORD and HUEBID_TEST_HASH to run it.");

        assertNotNull(rawPassword,
                "Chua khai bao bien moi truong HUEBID_TEST_PASSWORD.");
        assertNotNull(storedHash,
                "Chua khai bao bien moi truong HUEBID_TEST_HASH.");

        boolean matches = new BCryptPasswordEncoder().matches(rawPassword, storedHash);
        System.out.println("HUEBID BCrypt password matches SQL hash: " + matches);

        assertTrue(matches,
                "Mat khau dang nhap KHONG khop voi MatKhauMaHoa trong SQL Server.");
    }
}
