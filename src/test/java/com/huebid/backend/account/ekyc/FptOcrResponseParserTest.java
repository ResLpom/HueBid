package com.huebid.backend.account.ekyc;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

class FptOcrResponseParserTest {
    private static Map<String, Object> front(String id, String dob) {
        return Map.of("errorCode", 0, "data", List.of(Map.of(
                "type", "new", "id", id, "name", "NGUYỄN VĂN A", "dob", dob)));
    }
    private static Map<String, Object> back() {
        return Map.of("errorCode", "0", "data", List.of(Map.of("type", "new_back")));
    }

    @Test void returnsTrustedOcrFieldsFromTwoValidatedSides() {
        var result = FptOcrResponseParser.parse(front("012345678901", "02/03/1999"), back());
        assertEquals("012345678901", result.soCccd());
        assertEquals("NGUYỄN VĂN A", result.hoTen());
        assertEquals(LocalDate.of(1999, 3, 2), result.ngaySinh());
    }
    @Test void rejectsFakeOrWrongLengthId() {
        assertThrows(IllegalArgumentException.class,
                () -> FptOcrResponseParser.parse(front("123456789", "02/03/1999"), back()));
    }
    @Test void rejectsUnreadableDate() {
        assertThrows(IllegalArgumentException.class,
                () -> FptOcrResponseParser.parse(front("012345678901", "31/02/1999"), back()));
    }
    @Test void rejectsFrontProvidedAsBack() {
        assertThrows(IllegalArgumentException.class,
                () -> FptOcrResponseParser.parse(front("012345678901", "02/03/1999"), front("012345678901", "02/03/1999")));
    }
    @Test void rejectsProviderFailure() {
        assertThrows(IllegalArgumentException.class,
                () -> FptOcrResponseParser.parse(Map.of("errorCode", 3, "data", List.of()), back()));
    }
    @Test void rejectsEmptyOcrRows() {
        assertThrows(IllegalArgumentException.class,
                () -> FptOcrResponseParser.parse(Map.of("errorCode", 0, "data", List.of()), back()));
    }
}
