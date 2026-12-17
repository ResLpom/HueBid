package com.huebid.backend.account.ekyc;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Parses the documented FPT.AI Vietnamese ID Recognition response.
 * No text from an unverified response is used to approve an eKYC record.
 */
final class FptOcrResponseParser {
    private FptOcrResponseParser() { }

    static EkycVerificationProvider.OcrResult parse(Map<?, ?> front, Map<?, ?> back) {
        Map<?, ?> f = firstRow(front);
        Map<?, ?> b = firstRow(back);

        String frontType = field(f, "type").toLowerCase(Locale.ROOT);
        String backType = field(b, "type").toLowerCase(Locale.ROOT);
        // Both surfaces must be recognized as a new-style 12-digit ID card.
        if (!"new".equals(frontType) || !"new_back".equals(backType)) {
            throw new IllegalArgumentException("OCR không xác định được đúng hai mặt thẻ căn cước 12 số");
        }

        String id = field(f, "id");
        String name = field(f, "name");
        String dob = field(f, "dob");
        if (!id.matches("[0-9]{12}")) {
            throw new IllegalArgumentException("OCR không đọc được số căn cước 12 chữ số");
        }
        if (name.isBlank() || name.length() > 150 || "N/A".equalsIgnoreCase(name)) {
            throw new IllegalArgumentException("OCR không đọc được họ tên hợp lệ");
        }
        LocalDate birthDate = parseDob(dob);
        if (birthDate.isAfter(LocalDate.now()) || birthDate.isBefore(LocalDate.of(1900, 1, 1))) {
            throw new IllegalArgumentException("Ngày sinh OCR ngoài khoảng cho phép");
        }
        return new EkycVerificationProvider.OcrResult(id, name, birthDate);
    }

    private static Map<?, ?> firstRow(Map<?, ?> response) {
        if (response == null || !"0".equals(String.valueOf(response.get("errorCode")))) {
            throw new IllegalArgumentException("Dịch vụ OCR không trả về kết quả hợp lệ");
        }
        Object data = response.get("data");
        if (!(data instanceof List<?> items) || items.isEmpty() || !(items.get(0) instanceof Map<?, ?> row)) {
            throw new IllegalArgumentException("Dữ liệu OCR trống");
        }
        return row;
    }

    private static String field(Map<?, ?> row, String key) {
        Object value = row.get(key);
        return value instanceof String text ? text.trim() : "";
    }

    private static LocalDate parseDob(String input) {
        if (input == null || input.isBlank() || "N/A".equalsIgnoreCase(input)) {
            throw new IllegalArgumentException("OCR không đọc được ngày sinh");
        }
        for (String pattern : new String[] {"dd/MM/uuuu", "dd-MM-uuuu", "uuuu-MM-dd"}) {
            try {
                return LocalDate.parse(input.trim(), DateTimeFormatter.ofPattern(pattern)
                        .withResolverStyle(ResolverStyle.STRICT));
            } catch (DateTimeParseException ignored) {
                // Try another documented/common date representation.
            }
        }
        throw new IllegalArgumentException("Định dạng ngày sinh OCR không hợp lệ");
    }
}
