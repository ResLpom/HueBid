package com.huebid.backend.product.review;

import com.huebid.backend.product.draft.SellerDraftRequest;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import static org.junit.jupiter.api.Assertions.*;

class PrdReviewRulesTest {
    private SellerDraftRequest draft(BigDecimal reserve) {
        return new SellerDraftRequest(1L,"Binh gom co Hue","Gom thu nghiem","Tot",
                "Hue","Hue","TEST",new BigDecimal("1000000"),reserve,
                new BigDecimal("100000"),new BigDecimal("200000"),null,null);
    }

    @Test void validSubmission() {
        assertDoesNotThrow(()->PrdReviewRules.validateSubmit(draft(new BigDecimal("1200000")),1,1,true));
    }
    @Test void missingImage() {
        assertThrows(IllegalArgumentException.class,
                ()->PrdReviewRules.validateSubmit(draft(new BigDecimal("1200000")),0,1,true));
    }
    @Test void missingDocument() {
        assertThrows(IllegalArgumentException.class,
                ()->PrdReviewRules.validateSubmit(draft(new BigDecimal("1200000")),1,0,true));
    }
    @Test void reserveTooSmall() {
        assertThrows(IllegalArgumentException.class,
                ()->PrdReviewRules.validateSubmit(draft(new BigDecimal("500000")),1,1,true));
    }
    @Test void preventDuplicateAndStale() {
        assertThrows(IllegalArgumentException.class,()->PrdReviewRules.requireSubmittableStatus("APPROVED"));
        assertThrows(IllegalArgumentException.class,()->PrdReviewRules.requirePending("APPROVED"));
    }
    @Test void rejectNeedsReason() {
        assertThrows(IllegalArgumentException.class,()->PrdReviewRules.requireReason("  "));
        assertEquals("Bo sung nguon goc",PrdReviewRules.requireReason(" Bo sung nguon goc "));
    }
    @Test void approveNeedsHumanConfirmation() {
        assertThrows(IllegalArgumentException.class,
                ()->PrdReviewRules.approvalNote(new PrdReviewDto.Decision("OK",false)));
        assertEquals("checked",PrdReviewRules.approvalNote(new PrdReviewDto.Decision("checked",true)));
    }
}
