package com.huebid.backend.integrated.pay;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Locale;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/** Live bank-transfer QR configuration. Live credits are allowed only on HueBid. */
@Component
public class SePayQrConfiguration {
    private static final String ALPHABET = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ";
    private static final SecureRandom RANDOM = new SecureRandom();
    private final Environment environment;

    public SePayQrConfiguration(Environment environment) {
        this.environment = environment;
    }

    public boolean isEnabledFor(String databaseName) {
        return "HueBid".equalsIgnoreCase(databaseName)
                && Boolean.parseBoolean(environment.getProperty("huebid.payment.qr.enabled", "false"))
                && isBankConfigurationPresent()
                && webhookSecret().length() >= 32;
    }

    public boolean isWebhookSecretConfigured() {
        return webhookSecret().length() >= 32;
    }

    public boolean isBankConfigurationPresent() {
        boolean base = bankCode().matches("[A-Za-z0-9_-]{2,30}")
                && accountNumber().matches("[0-9]{6,30}")
                && !accountName().isBlank()
                && accountName().length() <= 100;
        if (!base) return false;
        try {
            paymentCodePrefix();
            expiryMinutes();
            return true;
        } catch (IllegalStateException ex) {
            return false;
        }
    }

    public String webhookSecret() {
        return environment.getProperty("huebid.payment.qr.webhook-secret", "").trim();
    }

    public String bankCode() {
        return environment.getProperty("huebid.payment.qr.bank-code", "").trim();
    }

    public String accountNumber() {
        return environment.getProperty("huebid.payment.qr.account-number", "").trim();
    }

    public String accountName() {
        return environment.getProperty("huebid.payment.qr.account-name", "").trim();
    }

    public String paymentCodePrefix() {
        String value = environment.getProperty("huebid.payment.qr.payment-code-prefix", "HB")
                .trim().toUpperCase(Locale.ROOT);
        if (!value.matches("[A-Z]{2,5}")) {
            throw new IllegalStateException("HUEBID_QR_CODE_PREFIX must contain 2-5 uppercase letters");
        }
        return value;
    }

    public int expiryMinutes() {
        int value = environment.getProperty("huebid.payment.qr.expiry-minutes", Integer.class, 15);
        if (value < 5 || value > 60) {
            throw new IllegalStateException("HUEBID_QR_EXPIRY_MINUTES must be between 5 and 60");
        }
        return value;
    }

    public String newPaymentCode() {
        StringBuilder code = new StringBuilder(paymentCodePrefix());
        for (int i = 0; i < 12; i++) {
            code.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
        }
        return code.toString();
    }

    public String qrImageUrl(long amount, String paymentCode) {
        return "https://vietqr.app/img"
                + "?acc=" + encode(accountNumber())
                + "&bank=" + encode(bankCode())
                + "&amount=" + amount
                + "&des=" + encode(paymentCode);
    }

    public String paymentCodePattern() {
        return "^" + paymentCodePrefix() + "[A-Z0-9]{12}$";
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }
}
