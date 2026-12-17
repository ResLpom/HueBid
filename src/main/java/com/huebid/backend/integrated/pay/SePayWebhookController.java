package com.huebid.backend.integrated.pay;

import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Public route; all requests pass HMAC verification before payment processing. */
@RestController
@RequestMapping("/api/v1/wallet/webhooks")
public class SePayWebhookController {
    private final JdbcTemplate jdbc;
    private final SePayQrConfiguration configuration;
    private final SePayWebhookSignatureVerifier verifier;
    private final SePayWebhookService service;

    public SePayWebhookController(
            JdbcTemplate jdbc,
            SePayQrConfiguration configuration,
            SePayWebhookSignatureVerifier verifier,
            SePayWebhookService service) {
        this.jdbc = jdbc;
        this.configuration = configuration;
        this.verifier = verifier;
        this.service = service;
    }

    @PostMapping("/sepay")
    public ResponseEntity<Map<String, Object>> receive(
            @RequestBody byte[] rawBody,
            @RequestHeader(name = "X-SePay-Signature", required = false) String signature,
            @RequestHeader(name = "X-SePay-Timestamp", required = false) String timestamp) {

        if (rawBody == null || rawBody.length == 0 || rawBody.length > 32 * 1024) {
            return ResponseEntity.badRequest()
                    .body(Map.of("success", false, "message", "Invalid webhook body"));
        }
        // Authenticate the raw request before touching the database.
        if (!verifier.verify(rawBody, signature, timestamp)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("success", false, "message", "Invalid SePay signature or timestamp"));
        }
        String database = jdbc.queryForObject("SELECT DB_NAME()", String.class);
        if (!configuration.isEnabledFor(database)) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(Map.of("success", false, "message", "QR payment webhook is not enabled"));
        }

        service.process(rawBody);
        // SePay expects HTTP 2xx and JSON {"success": true}.
        return ResponseEntity.ok(Map.of("success", true));
    }
}
