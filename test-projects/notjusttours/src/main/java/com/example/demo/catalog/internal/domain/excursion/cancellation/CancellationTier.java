package com.example.demo.catalog.internal.domain.excursion.cancellation;

import com.example.demo.catalog.internal.domain.excursion.ExcursionException;
import java.io.Serializable;

/**
 * One step of a {@link CancellationPolicy}: cancel at least {@code hoursBeforeDeparture} hours before pickup
 * and receive {@code refundPercent} (0..100) of the total back. {@code sortOrder} is the tier's position in
 * the policy's canonical (hours-descending) ordering. A pure value stored as part of the policy's JSON.
 */
public record CancellationTier(int hoursBeforeDeparture, int refundPercent, int sortOrder) implements Serializable {

    public CancellationTier {
        if (hoursBeforeDeparture < 0 || refundPercent < 0 || refundPercent > 100) {
            throw new ExcursionException.InvalidCancellationPolicy(
                    "tier requires hoursBeforeDeparture >= 0 and refundPercent in [0,100]");
        }
    }
}
