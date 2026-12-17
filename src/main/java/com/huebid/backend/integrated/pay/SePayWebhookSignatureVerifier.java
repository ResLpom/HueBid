package com.huebid.backend.integrated.pay;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Locale;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Component;

/** Verifies SePay HMAC-SHA256 over timestamp + "." + the exact raw request body. */
@Component
public class SePayWebhookSignatureVerifier {
    private static final long ALLOWED_CLOCK_SKEW_SECONDS = 300;
    private final SePayQrConfiguration configuration;

    public SePayWebhookSignatureVerifier(SePayQrConfiguration configuration) {
        this.configuration = configuration;
    }

    public boolean verify(byte[] rawBody, String signatureHeader, String timestampHeader) {
        if (rawBody == null || rawBody.length == 0
                || signatureHeader == null || timestampHeader == null
                || !configuration.isWebhookSecretConfigured()) {
            return false;
        }

        final long timestamp;
        try {
            timestamp = Long.parseLong(timestampHeader.trim());
        } catch (NumberFormatException ex) {
            return false;
        }

        long now = Instant.now().getEpochSecond();
        if (timestamp <= 0
                || timestamp < now - ALLOWED_CLOCK_SKEW_SECONDS
                || timestamp > now + ALLOWED_CLOCK_SKEW_SECONDS) {
            return false;
        }

        String signature = signatureHeader.trim().toLowerCase(Locale.ROOT);
        if (!signature.matches("sha256=[0-9a-f]{64}")) {
            return false;
        }

        try {
            String signedMessage = timestamp + "." + new String(rawBody, StandardCharsets.UTF_8);
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(
                    configuration.webhookSecret().getBytes(StandardCharsets.UTF_8),
                    "HmacSHA256"));
            String expected = "sha256=" + HexFormat.of().formatHex(
                    mac.doFinal(signedMessage.getBytes(StandardCharsets.UTF_8)));
            return MessageDigest.isEqual(
                    expected.getBytes(StandardCharsets.US_ASCII),
                    signature.getBytes(StandardCharsets.US_ASCII));
        } catch (Exception ex) {
            return false;
        }
    }
}
