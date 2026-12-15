package com.example.demo.transfers.internal.domain.suppliertransfer;

import com.example.demo.shared.domain.money.Money;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Embeddable;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.SQLRestriction;

/**
 * The trips of a {@link SupplierTransfer} — an embeddable value object wrapping the collection so the aggregate
 * never exposes a raw mutable list. The trips are owned by the aggregate (cascade). It is the single entry point:
 * registering a trip (from its attributes) and editing an existing one (by its id) are delegated here, each
 * locating the target {@link Trip} and calling its own method. Trips are never deleted — they are removed via a
 * state change ({@link Trip#remove()}).
 */
@Embeddable
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Trips {

    // Only non-removed trips are ever loaded into the aggregate; removed rows are kept in the DB but filtered out.
    @OneToMany(cascade = CascadeType.ALL)
    @JoinColumn(name = "supplier_transfer_id")
    @SQLRestriction("status <> 'REMOVED'")
    private List<Trip> trips = new ArrayList<>();

    /**
     * Register a trip from its attributes and add it — rejecting a duplicate selection (the same route + vehicle,
     * per {@link Trip}'s value equality).
     */
    public void addTrip(UUID supplierId, UUID vehicleId, UUID startArea, UUID targetArea, Money price) {
        Trip trip = Trip.registerTrip(supplierId, vehicleId, startArea, targetArea, price);
        if (trips.contains(trip)) {
            throw new IllegalArgumentException("a trip with the same selection (route + vehicle) already exists");
        }
        trips.add(trip);
    }

    /** Remove a trip — a state change to {@code REMOVED} (the row is kept). */
    public void removeTrip(UUID id) {
        require(id).remove();
    }

    /**
     * Remove every trip not already removed (a state change → {@code REMOVED}) — e.g. when the transfer's currency
     * changes. Returns the ids actually removed, so the aggregate can raise a {@code TripRemoved} per trip, exactly
     * as {@link #removeByVehicle} does.
     *
     * <p>The return value is what makes the removal visible downstream (D1). The live projection resweeps only the
     * transfer's *active* trips, so trips removed here fall outside that fan-out: without a per-trip event their
     * {@code transfer_lives} rows stayed LIVE and kept selling at old-currency prices until the daily sweep.
     */
    public List<UUID> removeAll() {
        List<UUID> affected = new ArrayList<>();
        trips.stream()
                .filter(trip -> !trip.isRemoved())
                .forEach(trip -> {
                    trip.remove();
                    trip.addIdTo(affected);
                });
        return affected;
    }

    /**
     * Deactivate every active trip that runs on the given vehicle — e.g. when that vehicle is deactivated. Already
     * inactive / removed trips are left untouched (only active ones can transition to inactive). Returns the ids of
     * the trips actually deactivated, so the aggregate can raise an event per affected trip.
     */
    public List<UUID> deactivateByVehicle(UUID vehicleId) {
        List<UUID> affected = new ArrayList<>();
        trips.stream()
                .filter(trip -> trip.hasVehicle(vehicleId) && trip.isActive())
                .forEach(trip -> {
                    trip.deactivate();
                    trip.addIdTo(affected);
                });
        return affected;
    }

    /**
     * Remove every trip that runs on the given vehicle (a state change → {@code REMOVED}) — e.g. when that vehicle
     * is retired. Trips already removed are skipped. Returns the ids of the trips actually removed, so the aggregate
     * can raise an event per affected trip.
     */
    public List<UUID> removeByVehicle(UUID vehicleId) {
        List<UUID> affected = new ArrayList<>();
        trips.stream()
                .filter(trip -> trip.hasVehicle(vehicleId) && !trip.isRemoved())
                .forEach(trip -> {
                    trip.remove();
                    trip.addIdTo(affected);
                });
        return affected;
    }

    /** The number of active (bookable) trips. */
    public int activeCount() {
        return (int) trips.stream().filter(Trip::isActive).count();
    }

    /** The number of distinct areas covered by active trips (each active trip's start + target). */
    public int coveredAreaCount() {
        Set<UUID> areas = new HashSet<>();
        trips.stream().filter(Trip::isActive).forEach(trip -> trip.addAreasTo(areas));
        return areas.size();
    }

    /** Activate a trip. */
    public void activate(UUID id) {
        require(id).activate();
    }

    /** Deactivate a trip. */
    public void deactivate(UUID id) {
        require(id).deactivate();
    }

    /** Locate the trip with the given id, or fail if the collection has none. */
    private Trip require(UUID id) {
        return trips.stream()
                .filter(trip -> trip.hasId(id))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("no trip with id: " + id));
    }
}
