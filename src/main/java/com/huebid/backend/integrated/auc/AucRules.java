package com.huebid.backend.integrated.auc;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;

/** Pure V2 auction policy helpers. */
public final class AucRules {
    private AucRules() {}

    public static boolean validBid(BigDecimal proposed, BigDecimal minimum, BigDecimal step) {
        return proposed != null && minimum != null && step != null && step.signum() > 0
                && proposed.compareTo(minimum) >= 0
                && proposed.subtract(minimum).remainder(step).signum() == 0;
    }

    /** A valid bid in the final 30 seconds resets the deadline to now + 30 seconds. */
    public static boolean extendThirtySeconds(LocalDateTime now, LocalDateTime deadline) {
        if (now == null || deadline == null) return false;
        long remaining = Duration.between(now, deadline).toMillis();
        return remaining > 0 && remaining <= 30_000;
    }

    /** SRS AUC-BR-14: reduction/cancellation is allowed only when more than 30s remain. */
    public static boolean canReduceOrCancelAutoBid(LocalDateTime now, LocalDateTime deadline) {
        if (now == null || deadline == null) return false;
        return Duration.between(now, deadline).toMillis() > 30_000;
    }

    /** Smallest legal price on the starting-price/step lattice that is strictly above threshold. */
    public static BigDecimal nextStepAbove(BigDecimal threshold, BigDecimal startingPrice, BigDecimal step) {
        if (threshold == null || startingPrice == null || step == null || step.signum() <= 0) {
            throw new IllegalArgumentException("Invalid auction price inputs");
        }
        if (threshold.compareTo(startingPrice) < 0) return startingPrice.add(step);
        BigDecimal delta = threshold.subtract(startingPrice);
        BigDecimal wholeSteps = delta.divideToIntegralValue(step);
        return startingPrice.add(wholeSteps.add(BigDecimal.ONE).multiply(step));
    }
}
