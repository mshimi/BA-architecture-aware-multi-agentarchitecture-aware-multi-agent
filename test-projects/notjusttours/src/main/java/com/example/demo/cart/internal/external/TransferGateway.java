package com.example.demo.cart.internal.external;

import com.example.demo.cart.CancellationSnapshot;
import com.example.demo.shared.domain.Result;
import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.domain.money.Money;
import com.example.demo.transfers.TransferPricing;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Anti-corruption gateway over the {@code transfers} module — the single place the booking module prices a selected
 * transfer trip. Wraps {@link TransferPricing} and maps its port types into booking-owned types (cancellation →
 * {@link CancellationSnapshot}), so no transfers type leaks past this gateway. The amount is the supplier
 * <strong>NET</strong> price; the booking module applies the platform markup via {@link MarkupGateway#forTransfer}.
 */
@Component("cartTransferGateway")
public class TransferGateway {

    private final TransferPricing pricing;

    TransferGateway(TransferPricing pricing) {
        this.pricing = pricing;
    }

    /**
     * Price one transfer trip for a pickup at {@code pickupAt} carrying {@code pax} passengers plus the extras'
     * capacity; a {@link QuoteFailure} when it cannot be quoted (not live, outside its booking window, or the
     * vehicle cannot seat them).
     */
    public Result<Quote, QuoteFailure> quote(UUID tripId, LocalDateTime pickupAt, int pax, List<UUID> extras) {
        return pricing.quote(tripId, pickupAt, pax, extras)
                .fold(quote -> Result.<Quote, QuoteFailure>success(toQuote(quote)),
                        failure -> Result.<Quote, QuoteFailure>failure(toFailure(failure)));
    }

    // ── mapping ────────────────────────────────────────────────────────────────────────────────────────────

    private static Quote toQuote(TransferPricing.Quote q) {
        TransferPricing.Quote.Vehicle v = q.vehicle();
        Quote.Vehicle vehicle = new Quote.Vehicle(v.make(), v.model(), v.category(), v.maxPax(), v.imageId(),
                new Quote.Features(v.features().airConditioning(), v.features().wifi(), v.features().childSeat(),
                        v.features().wheelchairAccessible()));
        return new Quote(q.tripId(), q.supplierId(), q.currency(), q.net(), vehicle,
                new Quote.Route(q.route().startAreaName(), q.route().targetAreaName()),
                toCancellation(q.cancellation()), q.horizonDays(), q.releaseHours(), q.zoneId());
    }

    private static CancellationSnapshot toCancellation(TransferPricing.Quote.Cancellation c) {
        if (c == null) {
            return null;
        }
        return new CancellationSnapshot(c.id(), c.name(), c.tiers().stream()
                .map(tier -> new CancellationSnapshot.Tier(tier.hoursBeforeDeparture(), tier.refundPercent()))
                .toList());
    }

    private static QuoteFailure toFailure(TransferPricing.Failure failure) {
        return switch (failure) {
            case NOT_LIVE -> QuoteFailure.NOT_LIVE;
            case OUTSIDE_BOOKING_WINDOW -> QuoteFailure.OUTSIDE_BOOKING_WINDOW;
            case INSUFFICIENT_CAPACITY -> QuoteFailure.INSUFFICIENT_CAPACITY;
        };
    }

    // ── booking-owned DTOs ─────────────────────────────────────────────────────────────────────────────────

    /**
     * The booking module's own view of a priced transfer trip — the supplier NET price plus the snapshot to freeze
     * onto the cart item (vehicle, route, cancellation, booking window).
     */
    public record Quote(UUID tripId, UUID supplierId, Currency currency, Money net, Vehicle vehicle, Route route,
            CancellationSnapshot cancellation, int horizonDays, int releaseHours,
            /** The IANA zone the leg's date + time are wall time in, as the transfers module resolved it. */
            String zoneId) {

        /** The vehicle serving the trip. */
        public record Vehicle(String make, String model, String category, int maxPax, UUID imageId,
                Features features) {
        }

        /** The vehicle's amenities. */
        public record Features(boolean airConditioning, boolean wifi, boolean childSeat, boolean wheelchairAccessible) {
        }

        /** The trip's route, as resolved area names. */
        public record Route(String startAreaName, String targetAreaName) {
        }
    }

    /** Why a transfer could not be priced — booking's own mirror of the transfers failure reasons. */
    public enum QuoteFailure {
        NOT_LIVE,
        OUTSIDE_BOOKING_WINDOW,
        INSUFFICIENT_CAPACITY
    }
}
