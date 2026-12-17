package com.huebid.backend.account.ekyc;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.junit.jupiter.api.Test;

import com.huebid.backend.common.exception.BusinessException;

class EkycSubmissionPolicyTest {
    private static final LocalDate DOB = LocalDate.of(1990, 8, 15);
    private static final EkycVerificationProvider.OcrResult OCR =
            new EkycVerificationProvider.OcrResult("012345678901", "Nguyen Van Test", DOB);

    @Test void sameOcrConfirmationIsAccepted() {
        assertDoesNotThrow(() -> EkycSubmissionPolicy.requireOcrConfirmation(
                OCR, "012345678901", "  nguyen   van TEST ", DOB));
    }

    @Test void differentCccdIsRejected() {
        assertThrows(BusinessException.class, () -> EkycSubmissionPolicy.requireOcrConfirmation(
                OCR, "012345678902", "Nguyen Van Test", DOB));
    }

    @Test void differentDateIsRejected() {
        assertThrows(BusinessException.class, () -> EkycSubmissionPolicy.requireOcrConfirmation(
                OCR, "012345678901", "Nguyen Van Test", DOB.plusDays(1)));
    }

    @Test void malformedVendorCccdIsRejected() {
        assertThrows(BusinessException.class, () -> EkycSubmissionPolicy.requireOcrConfirmation(
                new EkycVerificationProvider.OcrResult("123", "Nguyen Van Test", DOB),
                "123", "Nguyen Van Test", DOB));
    }

    @Test void scoreExactly80AndLivenessPasses() {
        assertDoesNotThrow(() -> EkycSubmissionPolicy.requireTrustedFace(
                new EkycVerificationProvider.FaceEvidence(true,
                        new BigDecimal("80.00"), new byte[]{1})));
    }

    @Test void scoreBelow80IsRejected() {
        assertThrows(BusinessException.class, () -> EkycSubmissionPolicy.requireTrustedFace(
                new EkycVerificationProvider.FaceEvidence(true,
                        new BigDecimal("79.99"), new byte[]{1})));
    }

    @Test void livenessFailureIsRejectedDespiteHighScore() {
        assertThrows(BusinessException.class, () -> EkycSubmissionPolicy.requireTrustedFace(
                new EkycVerificationProvider.FaceEvidence(false,
                        new BigDecimal("98.00"), new byte[]{1})));
    }

    @Test void missingVerifiedPhotoIsRejected() {
        assertThrows(BusinessException.class, () -> EkycSubmissionPolicy.requireTrustedFace(
                new EkycVerificationProvider.FaceEvidence(true,
                        new BigDecimal("95.00"), null)));
    }

    @Test void unconfiguredProviderAlwaysFailsClosed() {
        EkycVerificationProvider p = new UnconfiguredEkycProvider();
        assertThrows(EkycProviderUnavailableException.class, () -> p.readCccd(1L, new byte[1], new byte[1]));
        assertThrows(EkycProviderUnavailableException.class, () -> p.startFaceSession(1L, "sha256"));
        assertThrows(EkycProviderUnavailableException.class, () -> p.finishFaceSession(1L, "sha256", "opaque"));
    }
}
