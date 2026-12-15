package com.example.demo.catalog.internal.domain.excursion.transfer;

import com.example.demo.catalog.internal.domain.excursion.ExcursionException;
import jakarta.persistence.Embeddable;
import java.io.Serializable;

/**
 * The expected pickup window for a transfer, expressed as a range of minutes ({@code earliestMinutes} ..
 * {@code latestMinutes}) — e.g. "picked up 30–45 minutes before the excursion starts".
 *
 * <p>A small value object so an {@link AreaTransfer} can state a window rather than a single instant. Both
 * bounds are non-negative and {@code latestMinutes} is never before {@code earliestMinutes}; those are
 * structural invariants, not business rules.
 */
@Embeddable
public record PickupTimeWindow(int earliestMinutes, int latestMinutes) implements Serializable {

    public PickupTimeWindow {
        if (earliestMinutes < 0) {
            throw new ExcursionException.InvalidPickupWindow("earliestMinutes must not be negative");
        }
        if (latestMinutes < earliestMinutes) {
            throw new ExcursionException.InvalidPickupWindow(
                    "latestMinutes (" + latestMinutes + ") must not be before earliestMinutes (" + earliestMinutes + ")");
        }
    }

    public static PickupTimeWindow of(int earliestMinutes, int latestMinutes) {
        return new PickupTimeWindow(earliestMinutes, latestMinutes);
    }
}