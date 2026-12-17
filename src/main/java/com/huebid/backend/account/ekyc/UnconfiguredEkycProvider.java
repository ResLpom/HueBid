package com.huebid.backend.account.ekyc;

/** Fails closed until a real trusted provider adapter is installed. */
public class UnconfiguredEkycProvider implements EkycVerificationProvider {
    @Override
    public OcrResult readCccd(Long userId, byte[] front, byte[] back) {
        throw new EkycProviderUnavailableException();
    }

    @Override
    public FaceSession startFaceSession(Long userId, String documentSha256) {
        throw new EkycProviderUnavailableException();
    }

    @Override
    public FaceEvidence finishFaceSession(Long userId, String documentSha256, String sessionId) {
        throw new EkycProviderUnavailableException();
    }
}
