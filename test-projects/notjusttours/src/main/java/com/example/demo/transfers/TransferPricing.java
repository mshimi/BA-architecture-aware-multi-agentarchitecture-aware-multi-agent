package com.example.demo.transfers;

import com.example.demo.shared.domain.Result;
import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.domain.money.Money;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * The {@code transfers} module's public pricing port — the single surface other modules (e.g. {@code booking})
 * depend on to price one selected transfer trip for booking. Like {@code catalog}'s
 * {@link com.example.demo.catalog.BookingPricing} and {@code markup}'s
 * {@link com.example.demo.markup.MarkupProvider}, it is an interface plus its own value types living in the module
 * root; the implementation lives under {@code internal}. Callers never touch the transfers module's internal read
 * models.
 *
 * <p>The amount is the supplier <strong>NET</strong> price of the trip — the platform markup is applied by the
 * caller via the {@code markup} module. A trip is addressed by its {@code tripId} (the id the storefront search
 * returns per selected option); the quote succeeds only for a currently {@code LIVE} trip whose booking window
 * still admits {@code pickupAt} and whose vehicle can seat the party plus the extras' pax-weight.
 */
public interface TransferPricing {

    /**
     * Price the trip {@code tripId} for a pickup at {@code pickupAt}, carrying {@code pax} passengers plus the
     * capacity of {@code extras} (extra ids; each consumes pax-weight, none is charged). A {@link Failure} when the
     * trip is not sellable for the request.
     */
    Result<Quote, Failure> quote(UUID tripId, LocalDateTime pickupAt, int pax, List<UUID> extras);

    /**
     * The resolved <strong>NET</strong> price of the trip plus the snapshot the caller freezes onto the cart item:
     * the operating {@code supplierId}, the vehicle, the route (area names), the cancellation policy and the booking
     * window. Amounts are in the trip's own {@code currency}.
     */
    record Quote(
            UUID tripId,
            UUID supplierId,
            Currency currency,
            Money net,
            Vehicle vehicle,
            Route route,
            Cancellation cancellation,
            int horizonDays,
            int releaseHours,
            /**
             * The IANA zone this drive's date and pickup time are wall time in — the start area's city's.
             *
             * <p>Published so the caller freezes it with the booking instead of re-deriving it from the pickup
             * place. Those are two different questions with two different answers: the zone belongs to the
             * <em>route</em> the transfer runs, and only this module knows which area that starts in.
             */
            String zoneId) {

        /** The vehicle serving the trip. {@code category} is the reference category name, or {@code null}. */
        public record Vehicle(String make, String model, String category, int maxPax, UUID imageId,
                Features features) {
        }

        /** The vehicle's amenities. */
        public record Features(boolean airConditioning, boolean wifi, boolean childSeat,
                boolean wheelchairAccessible) {
        }

        /** The trip's route, as resolved area names. */
        public record Route(String startAreaName, String targetAreaName) {
        }

        /** The frozen cancellation policy — its id, name and refund tiers; {@code null} if the trip has none. */
        public record Cancellation(UUID id, String name, List<Tier> tiers) {

            /** One refund tier: how many hours before departure it applies, and what percent is refunded. */
            public record Tier(int hoursBeforeDeparture, int refundPercent) {
            }
        }
    }

    /** Why a trip could not be priced for booking. */
    enum Failure {
        /** No {@code LIVE} transfer exists for the trip id (it never existed, or is no longer on sale). */
        NOT_LIVE,
        /** The requested pickup instant falls outside the trip's booking window (release lead / horizon). */
        OUTSIDE_BOOKING_WINDOW,
        /** The trip's vehicle cannot seat the party plus the extras' pax-weight. */
        INSUFFICIENT_CAPACITY
    }
}
