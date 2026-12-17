package com.huebid.backend.product.tracking;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PrdSellerTrackingRulesTest {
    @Test void allMatchesWithoutStatusFilter() {
        assertNull(PrdSellerTrackingRules.filter("ALL"));
        assertNull(PrdSellerTrackingRules.filter(null));
        assertNull(PrdSellerTrackingRules.filter(" "));
    }

    @Test void allowOnlyKnownStatuses() {
        assertEquals("NEED_SUPPLEMENT", PrdSellerTrackingRules.filter("need_supplement"));
        assertThrows(IllegalArgumentException.class,
                () -> PrdSellerTrackingRules.filter("APPROVED' OR 1=1 --"));
    }

    @Test void paginationIsBounded() {
        assertDoesNotThrow(() -> PrdSellerTrackingRules.page(0, 20));
        assertThrows(IllegalArgumentException.class,
                () -> PrdSellerTrackingRules.page(-1, 20));
        assertThrows(IllegalArgumentException.class,
                () -> PrdSellerTrackingRules.page(0, 1000));
    }

    @Test void titlesMatchAuditActions() {
        assertEquals("Tai san da duoc phe duyet", PrdSellerTrackingRules.title("APPROVE"));
        assertThrows(IllegalArgumentException.class,
                () -> PrdSellerTrackingRules.title("SUBMIT"));
    }
}
