package com.huebid.backend.account.ekyc;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Trust boundary for an independently verified OCR + liveness/face-match service.
 *
 * A production implementation MUST:
 * - authenticate with its vendor server-to-server, never accept user-supplied scores;
 * - bind face sessions to userId + documentSha256 + a one-use nonce;
 * - validate liveness and document face match, return a captured face photo;
 * - reject expired/replayed/foreign sessions and keep credentials out of source;
 * - never log CCCD, raw images or vendor session proofs.
 *
 * No live provider is bundled; see UnconfiguredEkycProvider.
 */
public interface EkycVerificationProvider {

    record OcrResult(String soCccd, String hoTen, LocalDate ngaySinh) { }
    record FaceSession(String sessionId, String captureUrl) { }
    record FaceEvidence(boolean livePassed, BigDecimal matchScore, byte[] verifiedFaceImage) { }

    OcrResult readCccd(Long userId, byte[] front, byte[] back);

    FaceSession startFaceSession(Long userId, String documentSha256);

    FaceEvidence finishFaceSession(Long userId, String documentSha256, String sessionId);
}
