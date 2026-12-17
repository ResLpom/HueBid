package com.huebid.backend.integrated.auc;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class AucBidderIdentityMaskingTest {
    @Test
    void masksNameBeforeReturningItToPublicBidHistory() {
        String masked = AucService.maskBidderIdentity("Nguyễn Văn An", "an.nguyen@gmail.com", "0912345678");
        assertEquals("Nguyễn A***", masked);
        assertFalse(masked.contains("An"));
    }

    @Test
    void masksEmailWhenProfileNameIsMissing() {
        assertEquals("m***h@gmail.com",
                AucService.maskBidderIdentity(null, "minh@gmail.com", "0912345678"));
    }

    @Test
    void masksPhoneWhenNameAndEmailAreMissing() {
        assertEquals("09******78",
                AucService.maskBidderIdentity(null, null, "0912345678"));
    }
}
