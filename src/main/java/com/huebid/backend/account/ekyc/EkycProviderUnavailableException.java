package com.huebid.backend.account.ekyc;

public class EkycProviderUnavailableException extends RuntimeException {
    public EkycProviderUnavailableException() {
        super("Chua cau hinh dich vu OCR / xac minh khuon mat eKYC. Khong the gui duyet.");
    }
}
