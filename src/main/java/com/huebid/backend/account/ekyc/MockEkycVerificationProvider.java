package com.huebid.backend.account.ekyc;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import javax.imageio.ImageIO;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Primary;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import com.huebid.backend.common.exception.BusinessException;

/**
 * Development-only mock. NEVER real OCR, liveness, or identity evidence.
 * Mandatory guards: dev + ekyc-mock profile, explicit enable, local SQL Server,
 * explicit opt-in when targeting the existing HueBid database, and a separate
 * mock-only file store. Never use on a public host or with real ID images.
 */
@Component
@Primary // Overrides the C2 fail-closed fallback only while dev + ekyc-mock are active.
@Profile("dev & ekyc-mock & !ekyc-provider & !prod")
public class MockEkycVerificationProvider implements EkycVerificationProvider {
    private static final Logger log = LoggerFactory.getLogger(MockEkycVerificationProvider.class);
    private static final Duration SESSION_TTL = Duration.ofMinutes(5);

    public enum Scenario { PASS, LOW_SCORE, NOT_LIVE }

    private record DemoSession(String token, Long userId, String documentHash,
                               Instant expiresAt, Scenario scenario) { }

    private final ConcurrentHashMap<Long, DemoSession> sessions = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Long, Scenario> requestedScenarios = new ConcurrentHashMap<>();

    public MockEkycVerificationProvider(
            @Value("${HUEBID_MOCK_EKYC_ENABLED:false}") boolean explicitlyEnabled,
            @Value("${spring.datasource.url}") String jdbcUrl,
            @Value("${HUEBID_EKYC_STORAGE_DIR:}") String privateStore,
            @Value("${HUEBID_MOCK_EKYC_ALLOW_MAIN_DB:false}") boolean allowMainDatabase) {
        checkDemoEnvironment(explicitlyEnabled, jdbcUrl, privateStore, allowMainDatabase);
        log.warn("HUEBID MOCK eKYC ACTIVE: synthetic identity only, NOT real verification; allow-main-database-opt-in={}", allowMainDatabase);
    }

    /** Does not inspect actual ID content; do not upload real ID cards in mock mode. */
    @Override
    public OcrResult readCccd(Long userId, byte[] front, byte[] back) {
        checkUserId(userId);
        if (front == null || front.length == 0 || back == null || back.length == 0) {
            throw new BusinessException("MOCK: can co hai anh thu nghiem");
        }
        return new OcrResult(syntheticCccd(userId), "HUEBID DEMO USER", LocalDate.of(2000, 1, 1));
    }

    @Override
    public FaceSession startFaceSession(Long userId, String documentSha256) {
        checkUserId(userId);
        requireSha256(documentSha256);
        String token = "MOCK-" + UUID.randomUUID();
        Scenario scenario = requestedScenarios.getOrDefault(userId, Scenario.PASS);
        sessions.put(userId, new DemoSession(token, userId, documentSha256,
                Instant.now().plus(SESSION_TTL), scenario));
        return new FaceSession(token, "about:blank#HUEBID_MOCK_NO_CAMERA_REQUIRED");
    }

    @Override
    public FaceEvidence finishFaceSession(Long userId, String documentSha256, String sessionId) {
        checkUserId(userId);
        requireSha256(documentSha256);
        DemoSession session = sessions.get(userId);
        if (session == null || !Objects.equals(session.token(), sessionId)
                || !sessions.remove(userId, session)) {
            throw new BusinessException("MOCK: phien khong ton tai, da dung hoac bi thay the");
        }
        if (Instant.now().isAfter(session.expiresAt())
                || !Objects.equals(session.documentHash(), documentSha256)
                || !Objects.equals(session.userId(), userId)) {
            throw new BusinessException("MOCK: phien het han hoac anh CCCD da thay doi");
        }
        return switch (session.scenario()) {
            case PASS -> new FaceEvidence(true, new BigDecimal("96.50"), makeDemoPng());
            case LOW_SCORE -> new FaceEvidence(true, new BigDecimal("65.00"), makeDemoPng());
            case NOT_LIVE -> new FaceEvidence(false, new BigDecimal("96.50"), makeDemoPng());
        };
    }

    public Scenario configureScenario(Long userId, String value) {
        checkUserId(userId);
        Scenario scenario;
        try {
            scenario = Scenario.valueOf(value == null ? "" : value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new BusinessException("MOCK scenario chi nhan: PASS, LOW_SCORE, NOT_LIVE");
        }
        requestedScenarios.put(userId, scenario);
        sessions.remove(userId); // invalidate earlier session when changing the scenario
        return scenario;
    }

    public Scenario scenarioFor(Long userId) {
        checkUserId(userId);
        return requestedScenarios.getOrDefault(userId, Scenario.PASS);
    }

    public static String syntheticCccd(Long userId) {
        checkUserId(userId);
        return String.format(Locale.ROOT, "%012d", 900_000_000_000L + userId);
    }

    public static void checkDemoEnvironment(boolean enabled, String jdbcUrl, String store,
                                            boolean allowMainDatabase) {
        String url = jdbcUrl == null ? "" : jdbcUrl.toLowerCase(Locale.ROOT);
        String root = store == null ? "" : store.toLowerCase(Locale.ROOT).replace('\\', '/');
        boolean local = url.startsWith("jdbc:sqlserver://localhost:")
                || url.startsWith("jdbc:sqlserver://127.0.0.1:");
        boolean demoDb = url.matches(".*;databasename=huebiddemo(?:;.*|$)");
        boolean mainDb = allowMainDatabase
                && url.matches(".*;databasename=huebid(?:;.*|$)");
        boolean allowedDatabase = demoDb || mainDb;
        boolean isolatedFiles = root.contains("huebid-mock") && root.endsWith("/ekyc");
        if (!enabled || !local || !allowedDatabase || !isolatedFiles) {
            throw new IllegalStateException("MOCK eKYC refused: require explicit flag, LOCAL HueBidDemo "
                    + "or explicitly allowed local HueBid database, and isolated huebid-mock/ekyc directory");
        }
    }

    private static void checkUserId(Long userId) {
        if (userId == null || userId <= 0 || userId >= 100_000_000_000L) {
            throw new BusinessException("MOCK: ma nguoi dung khong hop le");
        }
    }

    private static void requireSha256(String hash) {
        if (hash == null || !hash.matches("[a-f0-9]{64}")) {
            throw new BusinessException("MOCK: document digest khong hop le");
        }
    }

    /** Artificial evidence image with conspicuous mock label; never a real person's face. */
    private static byte[] makeDemoPng() {
        BufferedImage image = new BufferedImage(400, 200, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        try {
            g.setColor(new Color(35, 45, 55));
            g.fillRect(0, 0, 400, 200);
            g.setColor(Color.WHITE);
            g.setFont(new Font("SansSerif", Font.BOLD, 29));
            g.drawString("MOCK ONLY", 90, 83);
            g.setFont(new Font("SansSerif", Font.PLAIN, 19));
            g.drawString("NOT ID VERIFIED", 106, 122);
        } finally {
            g.dispose();
        }
        try (ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            if (!ImageIO.write(image, "png", output)) {
                throw new IllegalStateException("PNG encoder unavailable");
            }
            return output.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("Cannot generate artificial mock evidence", e);
        }
    }
}
