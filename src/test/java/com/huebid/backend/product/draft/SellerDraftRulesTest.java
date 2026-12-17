package com.huebid.backend.product.draft;

import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import static org.junit.jupiter.api.Assertions.*;

class SellerDraftRulesTest {
    private SellerDraftRequest request(BigDecimal starting, BigDecimal reserve) {
        return new SellerDraftRequest(1L, "Gom su Hue", "Mo ta", "Tot", "Hue", "Hue", null,
                starting, reserve, null, null, null, null);
    }

    @Test void validDraftMayOmitPricesUntilSubmit() {
        assertDoesNotThrow(() -> SellerDraftRules.validate(request(null, null)));
    }
    @Test void reserveBelowStartRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> SellerDraftRules.validate(request(new BigDecimal("900000"), new BigDecimal("800000"))));
    }
    @Test void zeroPriceRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> SellerDraftRules.validate(request(BigDecimal.ZERO, null)));
    }
    @Test void enormousDecimalRejectedEvenWithExponent() {
        assertThrows(IllegalArgumentException.class,
                () -> SellerDraftRules.validate(request(new BigDecimal("1E20"), null)));
    }
    @Test void missingCategoryRejected() {
        SellerDraftRequest r = new SellerDraftRequest(null, "Gom su Hue", null, null,
                null, null, null, null, null, null, null, null, null);
        assertThrows(IllegalArgumentException.class, () -> SellerDraftRules.validate(r));
    }
    @Test void fractionalPriceRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> SellerDraftRules.validate(request(new BigDecimal("123.45"), null)));
    }
}
