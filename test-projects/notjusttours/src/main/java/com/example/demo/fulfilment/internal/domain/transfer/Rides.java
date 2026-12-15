package com.example.demo.fulfilment.internal.domain.transfer;

import com.example.demo.fulfilment.internal.domain.cancellation.CancellationSettlement;
import com.example.demo.fulfilment.internal.domain.cancellation.CancellationRequest;
import com.example.demo.fulfilment.internal.domain.agreement.ClosureChecker;
import com.example.demo.fulfilment.internal.domain.agreement.ClosureReadiness;
import com.example.demo.fulfilment.internal.domain.lifecycle.CustomerState;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Embeddable;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import java.util.List;

/**
 * All rides a booking has held, oldest first — only ever added to. This class owns the invariant: per
 * direction, at most one ride may have {@code CustomerState = CONFIRMED} at a moment — a round trip legally
 * holds two confirmed rides, one per direction.
 *
 * <p>A collection type rather than a bare field, so the booking above never filters a raw list: everything
 * that means "read across the rides" belongs here. That is also where the transfer side's answers to the
 * whole-booking questions — may it close, what does cancelling it come to — will live, since only this class
 * can ask all the rides at once.
 */
@Embeddable
public class Rides implements ClosureReadiness {

    /** In order, oldest first. */
    @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true)
    @JoinColumn(name = "booking_id", nullable = false)
    @OrderBy("origin.createdAt ASC")
    private List<Ride> rides;

    /**
     * The ride with this id — empty when the booking never held it.
     *
     * <p>Reads the field directly rather than asking each ride: they are in the same package, and a
     * {@code hasId} predicate on {@code Ride} existed only to work around a boundary that no longer exists.
     */
    public java.util.Optional<Ride> byId(java.util.UUID rideId) {
        return all().stream().filter(ride -> rideId != null && rideId.equals(ride.id)).findFirst();
    }

    /** Every ride standing in {@code status} with the customer, oldest first — empty when none does. */
    public List<Ride> byStatus(CustomerState.Status status) {
        return all().stream()
                .filter(ride -> ride.inCustomerState(status))
                .toList();
    }

    /**
     * Every ride the customer currently holds, oldest first — plural on purpose: a round trip legally holds two
     * confirmed rides, one per direction, so "the confirmed ride" does not exist here the way it does for trips.
     */
    public List<Ride> confirmed() {
        return byStatus(CustomerState.Status.CONFIRMED);
    }

    /** Every ride the booking has held, oldest first, unmodifiable — the read surface. */
    public List<Ride> all() {
        return rides == null ? List.of() : List.copyOf(rides);
    }

    /**
     * {@inheritDoc}
     *
     * <p>Every ride reports into the same checker, so a booking with four drives gets four chances to be
     * unfinished and the operator is told <em>which</em>. This is the reason the transfer side needed a
     * checker at all where a boolean sufficed for an excursion: one trip has one answer, four rides do not.
     *
     * <p>A booking that has held no rides at all is closable — there is nothing outstanding on it.
     */
    @Override
    public void checkClosable(ClosureChecker checker) {
        all().forEach(ride -> ride.checkClosable(checker));
    }

    /**
     * Call off every ride the customer still holds, and report what each settled.
     *
     * <p>Here rather than on the booking because this class owns every question asked across the rides — and
     * because "every ride still standing" is exactly the sort of filtering the booking must never do on a raw
     * list. Rides already cancelled are skipped rather than refused: a whole-booking cancellation that follows
     * a single-ride one is normal, not an error.
     *
     * @return one settlement per ride actually cancelled, oldest first; empty when none was standing
     */
    public List<CancellationSettlement> cancelAllStanding(java.time.LocalDateTime now,
            CancellationRequest request) {
        return confirmed().stream()
                .map(ride -> ride.cancel(now, request))
                .flatMap(java.util.Optional::stream)
                .toList();
    }

    public static Rides of(List<Ride> rides) {
        Rides list = new Rides();
        list.rides = rides == null ? List.of() : List.copyOf(rides);
        return list;
    }
}
