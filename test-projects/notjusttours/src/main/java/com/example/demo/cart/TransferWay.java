package com.example.demo.cart;

import com.example.demo.cart.CancellationSnapshot;
import com.example.demo.cart.PickupSnapshot;
import com.example.demo.cart.TransferBreakdown;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;

/**
 * A frozen snapshot of one leg of a booked transfer journey, stored as JSON on a {@link TransferCartItem} (one per
 * leg — the outbound, and the return of a round trip). It owns everything the cart / order needs to display and
 * honour the leg independently of the {@code transfers} module and its later changes: the selected {@code tripId},
 * the fulfilling {@code supplierId}, the resolved pickup and drop-off places, the pickup date + time, the vehicle,
 * the route area names, the cancellation policy, the booking window and the {@code zoneId} the pickup date + time
 * are wall time in. A booking-local copy — never a transfers-module type.
 */
public record TransferWay(
        TransferBreakdown.Leg leg,
        UUID tripId,
        UUID supplierId,
        PickupSnapshot pickup,
        PickupSnapshot dropoff,
        LocalDate date,
        LocalTime time,
        Vehicle vehicle,
        String startAreaName,
        String targetAreaName,
        CancellationSnapshot cancellation,
        int horizonDays,
        int releaseHours,
        /**
         * The IANA zone {@code date} + {@code time} are wall time in — the pickup place's city's, frozen when the
         * leg was priced. {@code null} for legs frozen before zones existed; readers substitute the business's own.
         */
        String zoneId) {

    /** The vehicle serving this leg — a frozen snapshot. {@code category} is the reference category name, or null. */
    public record Vehicle(String make, String model, String category, int maxPax, UUID imageId, Features features) {
    }

    /** The vehicle's amenities. */
    public record Features(boolean airConditioning, boolean wifi, boolean childSeat, boolean wheelchairAccessible) {
    }
}
