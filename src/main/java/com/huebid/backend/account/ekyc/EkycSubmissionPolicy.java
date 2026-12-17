package com.huebid.backend.account.ekyc;

import java.math.BigDecimal;
import java.text.Normalizer;
import java.time.LocalDate;
import java.util.Locale;

import com.huebid.backend.common.exception.BusinessException;

/** Rules applied exclusively to a TRUSTED provider result; no client face score accepted. */
public final class EkycSubmissionPolicy {
    public static final BigDecimal MIN_MATCH_SCORE = new BigDecimal("80.00");

    private EkycSubmissionPolicy() { }

    public static void requireOcrConfirmation(EkycVerificationProvider.OcrResult ocr,
                                               String confirmedCccd, String confirmedName,
                                               LocalDate confirmedDob) {
        if (ocr == null || ocr.soCccd() == null || ocr.hoTen() == null || ocr.ngaySinh() == null) {
            throw new BusinessException("OCR khong tra ve du thong tin CCCD; yeu cau chup lai");
        }
        if (!ocr.soCccd().matches("[0-9]{12}")) {
            throw new BusinessException("So CCCD OCR khong hop le (yeu cau 12 chu so)");
        }
        if (!ocr.soCccd().equals(confirmedCccd) || !normalizedName(ocr.hoTen()).equals(normalizedName(confirmedName))
                || !ocr.ngaySinh().equals(confirmedDob)) {
            throw new BusinessException("Thong tin xac nhan khong khop OCR; vui long kiem tra lai");
        }
    }

    public static void requireTrustedFace(EkycVerificationProvider.FaceEvidence face) {
        if (face == null || !face.livePassed() || face.matchScore() == null
                || face.matchScore().compareTo(MIN_MATCH_SCORE) < 0
                || face.matchScore().compareTo(new BigDecimal("100.00")) > 0
                || face.verifiedFaceImage() == null || face.verifiedFaceImage().length == 0) {
            throw new BusinessException("Chua xac nhan nguoi that va so khop khuon mat >= 80%; khong the gui duyet");
        }
    }

    private static String normalizedName(String value) {
        if (value == null) return "";
        return Normalizer.normalize(value, Normalizer.Form.NFC).trim()
                .replaceAll("\\s+", " ").toUpperCase(Locale.ROOT);
    }
}
