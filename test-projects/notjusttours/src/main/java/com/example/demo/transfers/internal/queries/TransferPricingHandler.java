package com.example.demo.transfers.internal.queries;

import com.example.demo.shared.domain.Result;
import com.example.demo.shared.domain.money.Money;
import com.example.demo.transfers.TransferPricing;
import com.example.demo.transfers.internal.domain.live.TransferLiveState;
import com.example.demo.transfers.internal.domain.suppliertransfer.CancellationPolicy;
import com.example.demo.transfers.internal.infrastructure.external.TransferRefGateway;
import com.example.demo.transfers.internal.infrastructure.external.TransferRefGateway.ExtraInfo;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Transfers-internal implementation of the public {@link TransferPricing} port. Reads the {@code LIVE} projection
 * row for the trip, re-validates the booking window and vehicle capacity (the client is untrusted), then maps the
 * denormalized row into the public NET {@link Quote} — so callers never touch the internal read model. Package-private;
 * reached only through the public interface.
 */
@Component
class TransferPricingHandler implements TransferPricing {

    private final TransferLiveSearchRepository transfers;
    private final TransferRefGateway transferRef;
    private final java.time.Clock clock;

    TransferPricingHandler(TransferLiveSearchRepository transfers, TransferRefGateway transferRef,
            java.time.Clock clock) {
        this.clock = clock;
        this.transfers = transfers;
        this.transferRef = transferRef;
    }

    @Override
    public Result<Quote, Failure> quote(UUID tripId, LocalDateTime pickupAt, int pax, List<UUID> extras) {
        TransferOptionView row = transfers.findByTripId(tripId, TransferLiveState.LIVE).orElse(null);
        if (row == null) {
            return Result.failure(Failure.NOT_LIVE);
        }
        if (pickupAt != null && !BookingWindow.bookableAt(row,
                com.example.demo.shared.domain.time.BusinessTime.now(clock, row.zone()), pickupAt)) {
            return Result.failure(Failure.OUTSIDE_BOOKING_WINDOW);
        }
        if (row.maxPax() < requiredSeats(pax, extras)) {
            return Result.failure(Failure.INSUFFICIENT_CAPACITY);
        }
        return Result.success(toQuote(row));
    }

    /** Seats the vehicle must have: the passengers plus the rounded-up pax-weight of the extras (unknown ids skipped). */
    private int requiredSeats(int pax, List<UUID> extras) {
        if (extras == null || extras.isEmpty()) {
            return pax;
        }
        double extrasWeight = extras.stream()
                .map(transferRef::extra)
                .flatMap(Optional::stream)
                .mapToDouble(ExtraInfo::paxValue)
                .sum();
        return (int) Math.ceil(pax + extrasWeight);
    }

    private static Quote toQuote(TransferOptionView row) {
        Quote.Vehicle vehicle = new Quote.Vehicle(
                row.vehicleMake(), row.vehicleModel(),
                row.vehicleCategory() == null ? null : row.vehicleCategory().name(),
                row.maxPax(), row.vehicleImageId(),
                new Quote.Features(row.airConditioning(), row.wifi(), row.childSeat(), row.wheelchairAccessible()));
        return new Quote(
                row.tripId(),
                row.supplierId(),
                row.currency(),
                Money.of(row.price(), row.currency()),
                vehicle,
                new Quote.Route(row.startAreaName(), row.targetAreaName()),
                toCancellation(row.cancellationPolicy()),
                row.horizonDays(),
                row.releaseHours(),
                row.zoneId());
    }

    private static Quote.Cancellation toCancellation(CancellationPolicy policy) {
        if (policy == null) {
            return null;
        }
        List<Quote.Cancellation.Tier> tiers = policy.tiers().stream()
                .map(tier -> new Quote.Cancellation.Tier(tier.hoursBeforeDeparture(), tier.refundPercent()))
                .toList();
        return new Quote.Cancellation(policy.id(), policy.name(), tiers);
    }
}
