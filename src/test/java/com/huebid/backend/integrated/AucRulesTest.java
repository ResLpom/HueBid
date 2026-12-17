package com.huebid.backend.integrated;

import com.huebid.backend.integrated.auc.AucRules;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AucRulesTest {
    @Test void stepAndMinimum() {
        assertTrue(AucRules.validBid(new BigDecimal("1100000"), new BigDecimal("1100000"), new BigDecimal("100000")));
        assertFalse(AucRules.validBid(new BigDecimal("1050000"), new BigDecimal("1100000"), new BigDecimal("100000")));
        assertFalse(AucRules.validBid(new BigDecimal("1150000"), new BigDecimal("1100000"), new BigDecimal("100000")));
        assertFalse(AucRules.validBid(new BigDecimal("1100000"), new BigDecimal("1100000"), BigDecimal.ZERO));
    }

    @Test void antiSnipingResetsOnlyForPositiveRemainingTimeUpToThirtySeconds() {
        var now = LocalDateTime.of(2026, 11, 6, 8, 0);
        assertTrue(AucRules.extendThirtySeconds(now, now.plusSeconds(10)));
        assertTrue(AucRules.extendThirtySeconds(now, now.plusSeconds(30)));
        assertFalse(AucRules.extendThirtySeconds(now, now.plusSeconds(31)));
        assertFalse(AucRules.extendThirtySeconds(now, now));
        assertFalse(AucRules.extendThirtySeconds(now, now.minusSeconds(1)));
    }

    @Test void autoBidReductionAndCancellationOnlyWhenMoreThanThirtySecondsRemain() {
        var now = LocalDateTime.of(2026, 11, 6, 8, 0);
        assertTrue(AucRules.canReduceOrCancelAutoBid(now, now.plusSeconds(31)));
        assertFalse(AucRules.canReduceOrCancelAutoBid(now, now.plusSeconds(30)));
        assertFalse(AucRules.canReduceOrCancelAutoBid(now, now.plusSeconds(5)));
    }

    @Test void nextStepAboveRoundsUpOnTheAuctionStepLattice() {
        var start = new BigDecimal("1000000");
        var step = new BigDecimal("100000");
        assertEquals(new BigDecimal("2000000"), AucRules.nextStepAbove(new BigDecimal("1900000"), start, step));
        assertEquals(new BigDecimal("2000000"), AucRules.nextStepAbove(new BigDecimal("1950000"), start, step));
        assertEquals(new BigDecimal("1100000"), AucRules.nextStepAbove(new BigDecimal("1000000"), start, step));
    }
}
