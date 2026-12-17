package com.huebid.backend.integrated.pay;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

class SePayWebhookSignatureVerifierTest {
    private static final String SECRET =
            "test-secret-which-is-long-enough-for-hmac-sha256";
    private SePayWebhookSignatureVerifier verifier;

    @BeforeEach
    void setUp() {
        MockEnvironment environment = new MockEnvironment()
                .withProperty("huebid.payment.qr.webhook-secret", SECRET);
        verifier = new SePayWebhookSignatureVerifier(
                new SePayQrConfiguration(environment));
    }

    @Test
    void acceptsSignatureForExactRawBodyAndFreshTimestamp() throws Exception {
        byte[] body = """
                {"id":92704,"transferType":"in","transferAmount":50000}
                """.getBytes(StandardCharsets.UTF_8);
        String timestamp = String.valueOf(Instant.now().getEpochSecond());

        assertTrue(verifier.verify(body, sign(timestamp, body), timestamp));
    }

    @Test
    void rejectsBodyChangedAfterSigning() throws Exception {
        byte[] signedBody = "{\"id\":92704}".getBytes(StandardCharsets.UTF_8);
        byte[] changedBody = "{\"id\":92705}".getBytes(StandardCharsets.UTF_8);
        String timestamp = String.valueOf(Instant.now().getEpochSecond());

        assertFalse(verifier.verify(changedBody, sign(timestamp, signedBody), timestamp));
    }

    @Test
    void rejectsStaleTimestamp() throws Exception {
        byte[] body = "{\"id\":92704}".getBytes(StandardCharsets.UTF_8);
        String timestamp = String.valueOf(Instant.now().getEpochSecond() - 600);

        assertFalse(verifier.verify(body, sign(timestamp, body), timestamp));
    }

    private static String sign(String timestamp, byte[] body) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        byte[] message = (timestamp + "." + new String(body, StandardCharsets.UTF_8))
                .getBytes(StandardCharsets.UTF_8);
        return "sha256=" + HexFormat.of().formatHex(mac.doFinal(message));
    }
}
