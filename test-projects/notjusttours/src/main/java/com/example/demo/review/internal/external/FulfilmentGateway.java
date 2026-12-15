package com.example.demo.review.internal.external;

import com.example.demo.fulfilment.BookingReviewFacts;
import com.example.demo.geography.LocationType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * ACL over the fulfilment module's two review seams — {@link BookingReviewFacts} (is this customer's
 * booking reviewable, excursion trip or transfer legs alike, and what subject was frozen on it) and
 * {@link com.example.demo.fulfilment.FulfilmentGateway#recordExcursionReviewed} (the submitted total,
 * stamped back — excursions only; a transfer submit deliberately never touches fulfilment). Both
 * one-directional {@code review → fulfilment}; fulfilment never imports review.
 */
@Component("reviewFulfilmentGateway")
public class FulfilmentGateway {

    private final BookingReviewFacts facts;
    private final com.example.demo.fulfilment.FulfilmentGateway fulfilment;

    FulfilmentGateway(BookingReviewFacts facts, com.example.demo.fulfilment.FulfilmentGateway fulfilment) {
        this.facts = facts;
        this.fulfilment = fulfilment;
    }

    /** Empty for unknown/foreign/non-excursion — the review module cannot tell which, by design. */
    public Optional<ExcursionSubject> excursionSubject(String bookingReference, UUID customerId) {
        return facts.excursionSubject(bookingReference, customerId)
                .map(s -> new ExcursionSubject(s.completed(), s.excursionId(), s.excursionSlug(), s.supplierId()));
    }

    /** Stamp the submitted overall rating onto the trip — idempotent and lenient on fulfilment's side. */
    public void recordExcursionReviewed(String bookingReference, int overallRating) {
        fulfilment.recordExcursionReviewed(bookingReference, overallRating);
    }

    /** Empty for unknown/foreign/non-transfer — the same deliberate indistinguishability. */
    public Optional<TransferSubject> transferSubject(String bookingReference, UUID customerId) {
        return facts.transferSubject(bookingReference, customerId)
                .map(subject -> new TransferSubject(subject.legs().stream()
                        .map(leg -> new TransferLeg(leg.legIndex(), leg.completed(), leg.tripId(),
                                leg.supplierId(), leg.fromType(), leg.toType(), leg.vehicleId()))
                        .toList()));
    }

    /** The review module's own copy of the subject — no fulfilment types leak past this gateway. */
    public record ExcursionSubject(boolean completed, UUID excursionId, String excursionSlug, UUID supplierId) {
    }

    /** Every leg the booking has held, completed or not, in {@code legIndex} order. */
    public record TransferSubject(List<TransferLeg> legs) {
    }

    /**
     * One ride as a review subject. {@code legIndex} is stable (position in fulfilment's append-only ride
     * list) — safe to key the {@code (reference, leg)} uniqueness on. Place types are nullable: a leg whose
     * route was never captured gets the general review points only. {@code vehicleId} is null until
     * fulfilment's vehicle snapshot carries an id.
     */
    public record TransferLeg(int legIndex, boolean completed, UUID tripId, UUID supplierId,
            LocationType fromType, LocationType toType, UUID vehicleId) {
    }
}
