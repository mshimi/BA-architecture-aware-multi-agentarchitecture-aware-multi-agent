package com.example.demo.review.internal.domain;

import com.example.demo.review.ReviewedService;
import jakarta.persistence.Column;
import jakarta.persistence.DiscriminatorValue;
import jakarta.persistence.Entity;
import java.util.List;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * A review of one leg of a completed transfer booking ({@code TRANSFER} discriminator) — each journey leg
 * is its own subject with its own {@code legIndex}, because legs can have different suppliers and
 * vehicles. Carries the leg's frozen {@code tripId} (the reviewed transfer trip) and its
 * {@code vehicleId} when known ({@code null} today — the booking's frozen vehicle snapshot carries no id
 * yet; a cart/transfers follow-up).
 */
@Entity
@DiscriminatorValue("TRANSFER")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class TransferReview extends Review {

    /** The reviewed transfer trip (loose reference, frozen from the leg). */
    @Column(name = "trip_id")
    private UUID tripId;

    /** The leg's vehicle — lets vehicle stats aggregate over reviews once the id is frozen upstream. */
    @Column(name = "vehicle_id")
    private UUID vehicleId;

    private TransferReview(UUID id, String bookingReference, int legIndex, UUID ownerId, UUID tripId,
            UUID supplierId, UUID vehicleId, List<ReviewPointSnapshot> points) {
        super(id, bookingReference, legIndex, ownerId, supplierId, points);
        this.tripId = tripId;
        this.vehicleId = vehicleId;
    }

    /** Open the review for one journey leg — called by the booking-completed listener, once per leg. */
    public static TransferReview open(String bookingReference, int legIndex, UUID ownerId, UUID tripId,
            UUID supplierId, UUID vehicleId, List<ReviewPointSnapshot> points) {
        return new TransferReview(UUID.randomUUID(), bookingReference, legIndex, ownerId, tripId, supplierId,
                vehicleId, points);
    }

    @Override
    public ReviewedService serviceKind() {
        return ReviewedService.TRANSFER;
    }

    @Override
    public UUID serviceId() {
        return tripId;
    }

    public UUID tripId() {
        return tripId;
    }

    public UUID vehicleId() {
        return vehicleId;
    }
}