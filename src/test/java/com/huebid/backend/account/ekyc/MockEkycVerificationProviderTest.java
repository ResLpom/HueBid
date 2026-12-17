package com.huebid.backend.account.ekyc;

import com.huebid.backend.common.exception.BusinessException;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import static org.junit.jupiter.api.Assertions.*;

class MockEkycVerificationProviderTest {
    private static final String URL = "jdbc:sqlserver://localhost:1433;databaseName=HueBidDemo;encrypt=true";
    private static final String DIR = "G:/HUSC09_HUEBID/huebid-mock/ekyc";
    private static final String MAIN_URL = "jdbc:sqlserver://localhost:1433;databaseName=HueBid;encrypt=true";
    private static final String HASH = "a".repeat(64);

    private MockEkycVerificationProvider mock() {
        return new MockEkycVerificationProvider(true, URL, DIR, false);
    }

    @Test void refusesHueBidWithoutExplicitOptIn() {
        assertThrows(IllegalStateException.class, () ->
                new MockEkycVerificationProvider(true, MAIN_URL, DIR, false));
    }


    @Test void allowsLocalHueBidOnlyWithExplicitOptIn() {
        assertDoesNotThrow(() ->
                new MockEkycVerificationProvider(true, MAIN_URL, DIR, true));
    }

    @Test void refusesRemoteHueBidEvenWithExplicitOptIn() {
        assertThrows(IllegalStateException.class, () ->
                new MockEkycVerificationProvider(true,
                        "jdbc:sqlserver://dbserver:1433;databaseName=HueBid;encrypt=true", DIR, true));
    }

    @Test void refusesRemoteDatabaseEvenWhenItIsNamedDemo() {
        assertThrows(IllegalStateException.class, () ->
                new MockEkycVerificationProvider(true,
                        "jdbc:sqlserver://dbserver:1433;databaseName=HueBidDemo;encrypt=true", DIR, false));
    }

    @Test void refusesWhenFlagNotEnabled() {
        assertThrows(IllegalStateException.class, () ->
                new MockEkycVerificationProvider(false, URL, DIR, false));
    }

    @Test void refusesNonDemoStorage() {
        assertThrows(IllegalStateException.class, () ->
                new MockEkycVerificationProvider(true, URL, "G:/huebid-private/ekyc", false));
    }


    @Test void returnsOnlySyntheticOcrValues() {
        var result = mock().readCccd(1L, new byte[] {1}, new byte[] {2});
        assertEquals("900000000001", result.soCccd());
        assertEquals("HUEBID DEMO USER", result.hoTen());
        assertEquals(java.time.LocalDate.of(2000, 1, 1), result.ngaySinh());
    }

    @Test void rejectsUnknownScenario() {
        assertThrows(BusinessException.class, () -> mock().configureScenario(1L, "REAL_FACE"));
    }

    @Test void createsDistinctSyntheticIdentities() {
        assertEquals("900000000001", MockEkycVerificationProvider.syntheticCccd(1L));
        assertNotEquals(MockEkycVerificationProvider.syntheticCccd(1L),
                        MockEkycVerificationProvider.syntheticCccd(2L));
    }

    @Test void passScenarioCreatesUsableEvidence() {
        var p = mock();
        var faceSession = p.startFaceSession(1L, HASH);
        var face = p.finishFaceSession(1L, HASH, faceSession.sessionId());
        assertTrue(face.livePassed());
        assertTrue(face.matchScore().compareTo(new BigDecimal("80")) >= 0);
        assertTrue(face.verifiedFaceImage().length > 100);
        EkycSubmissionPolicy.requireTrustedFace(face);
    }

    @Test void rejectsReplay() {
        var p = mock();
        var faceSession = p.startFaceSession(1L, HASH);
        p.finishFaceSession(1L, HASH, faceSession.sessionId());
        assertThrows(BusinessException.class, () ->
                p.finishFaceSession(1L, HASH, faceSession.sessionId()));
    }

    @Test void rejectsDifferentUserAndDocument() {
        var p = mock();
        var faceSession = p.startFaceSession(1L, HASH);
        assertThrows(BusinessException.class, () ->
                p.finishFaceSession(2L, HASH, faceSession.sessionId()));
        assertThrows(BusinessException.class, () ->
                p.finishFaceSession(1L, "b".repeat(64), faceSession.sessionId()));
    }

    @Test void refusesLowScore() {
        var p = mock();
        p.configureScenario(1L, "LOW_SCORE");
        var s = p.startFaceSession(1L, HASH);
        var evidence = p.finishFaceSession(1L, HASH, s.sessionId());
        assertThrows(BusinessException.class, () -> EkycSubmissionPolicy.requireTrustedFace(evidence));
    }

    @Test void refusesNotLive() {
        var p = mock();
        p.configureScenario(1L, "NOT_LIVE");
        var s = p.startFaceSession(1L, HASH);
        var evidence = p.finishFaceSession(1L, HASH, s.sessionId());
        assertThrows(BusinessException.class, () -> EkycSubmissionPolicy.requireTrustedFace(evidence));
    }

    @Test void scenarioChangeInvalidatesSession() {
        var p = mock();
        var s = p.startFaceSession(1L, HASH);
        p.configureScenario(1L, "LOW_SCORE");
        assertThrows(BusinessException.class, () -> p.finishFaceSession(1L, HASH, s.sessionId()));
    }
}
