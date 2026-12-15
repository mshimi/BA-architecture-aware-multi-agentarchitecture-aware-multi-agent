package com.example.demo.fulfilment;

import com.example.demo.geography.LocationType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Small read port for the review module: what fulfilment knows about a booking that a review needs before it
 * can be opened — whether the trip actually ran, and the subject frozen on it. Same shape of seam as
 * {@code catalog.ExcursionReviewFacts}; a one-directional dependency {@code review → fulfilment}, like
 * finance's use of {@link FulfilmentGateway}. An implementation lives under {@code internal/queries}.
 */
public interface BookingReviewFacts {

    /**
     * Empty for an unknown reference, a booking not owned by this customer, or a non-excursion booking —
     * deliberately indistinguishable, so a caller can never probe another customer's bookings.
     */
    Optional<ExcursionSubject> excursionSubject(String bookingReference, UUID customerId);

    /**
     * The excursion trip as a review subject. {@code completed} is the customer-state verdict — only a
     * completed trip is reviewable. {@code supplierId} may be null (never assigned); the caller treats that
     * as not reviewable, since a review demands someone to be reviewed.
     */
    record ExcursionSubject(boolean completed, UUID excursionId, String excursionSlug, UUID supplierId) {
    }

    /**
     * Empty for an unknown reference, a booking not owned by this customer, or a non-transfer booking —
     * the same deliberate indistinguishability as {@link #excursionSubject}.
     */
    Optional<TransferSubject> transferSubject(String bookingReference, UUID customerId);

    /** Every leg the booking has ever held, completed or not, in {@code legIndex} order. */
    record TransferSubject(List<TransferLeg> legs) {
    }

    /**
     * One ride as a review subject. {@code legIndex} is the ride's position in the booking's append-only
     * ride list — stable forever, which is what the review module's {@code (reference, leg)} uniqueness
     * keys on. {@code tripId} is the catalog transfer trip, {@code supplierId} is per-ride (a round trip
     * may run on two suppliers). The place types are the public {@code geography} enum, mapped by name
     * from the frozen snapshot — a name geography no longer knows folds to null, which downstream treats
     * as "route never captured" (general review points only). {@code vehicleId} is null today: the frozen
     * vehicle snapshot carries no id yet; the seam carries the field so closing that gap touches only
     * this module.
     */
    record TransferLeg(int legIndex, boolean completed, UUID rideId, UUID tripId, UUID supplierId,
            LocationType fromType, LocationType toType, UUID vehicleId) {
    }
}
