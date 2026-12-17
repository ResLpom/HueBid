package com.huebid.backend.account.service;

import org.junit.jupiter.api.Test;
import org.springframework.core.env.StandardEnvironment;

import com.huebid.backend.common.exception.BusinessException;

import static org.junit.jupiter.api.Assertions.*;

class TwilioSmsGatewayTest {

    private static StandardEnvironment activeEnvironment(String profile) {
        StandardEnvironment environment = new StandardEnvironment();
        environment.setActiveProfiles(profile);
        return environment;
    }

    @Test
    void consoleMockIsAvailableOnlyForLocalDevAndDoesNotCallTwilio() {
        var dev = activeEnvironment("dev");
        var gateway = new TwilioSmsGateway("", "", "", true, "127.0.0.1", dev);

        assertTrue(gateway.demoConsoleMode());
        assertTrue(gateway.configured());
        assertDoesNotThrow(() -> gateway.send("0912345678", "123456"));
    }

    @Test
    void consoleMockIsRejectedWhenBackendIsNotBoundToLoopback() {
        var dev = activeEnvironment("dev");
        var gateway = new TwilioSmsGateway("", "", "", true, "", dev);

        assertFalse(gateway.demoConsoleMode());
        assertFalse(gateway.configured());
        assertThrows(BusinessException.class, () -> gateway.send("0912345678", "123456"));
    }

    @Test
    void consoleMockIsRejectedOutsideDevProfile() {
        var prod = activeEnvironment("prod");
        var gateway = new TwilioSmsGateway("", "", "", true, "127.0.0.1", prod);

        assertFalse(gateway.demoConsoleMode());
        assertFalse(gateway.configured());
        assertThrows(BusinessException.class, () -> gateway.send("0912345678", "123456"));
    }
}
