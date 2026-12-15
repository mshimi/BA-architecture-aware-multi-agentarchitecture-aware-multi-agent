package com.example.demo.transfers.internal.domain.suppliertransfer;

import com.example.demo.shared.domain.money.Money;
import jakarta.persistence.AttributeOverride;
import jakarta.persistence.AttributeOverrides;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.Collection;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * A trip — a plain entity (not an aggregate root) within the supplier-transfer aggregate: a priced journey on
 * a {@link #vehicleId vehicle} from a {@link #startArea start} area to a {@link #targetArea target} area.
 * Value-equal by its <em>selection</em> (route + vehicle), not by identity — so duplicate selections can be
 * detected.
 *
 * <p>The trip's <strong>selection</strong> (route + vehicle) and <strong>price</strong> are immutable once
 * registered — to change them, remove the trip and register a new one. Only its {@link TripState state} can be
 * changed ({@link #activate()} / {@link #deactivate()} / {@link #remove()}).
 */
@Entity
@Table(name = "transfer_trips")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Trip {

    @Id
    private UUID id;

    @Column(name = "supplier_id", nullable = false)
    private UUID supplierId;

    /** Loose id reference to the {@code transfers} vehicle this trip runs on. */
    @Column(name = "vehicle_id", nullable = false)
    private UUID vehicleId;

    /** Loose id reference to the {@code geography} area this trip starts from. */
    @Column(name = "start_area", nullable = false)
    private UUID startArea;

    /** Loose id reference to the {@code geography} area this trip ends at. */
    @Column(name = "target_area", nullable = false)
    private UUID targetArea;

    /** The trip's price — an amount in its own currency (embedded {@link Money} value object). */
    @Embedded
    @AttributeOverrides({
        @AttributeOverride(name = "amount", column = @Column(name = "price_amount", nullable = false)),
        @AttributeOverride(name = "currency", column = @Column(name = "price_currency", length = 3, nullable = false))
    })
    private Money price;

    /** The lifecycle state (status) of the trip — starts {@code DRAFT}; the only mutable part of a trip. */
    @Embedded
    private TripState state;

    /** Register a new trip for {@code supplierId} on {@code vehicleId}, from {@code startArea} to {@code targetArea}. */
    public static Trip registerTrip(UUID supplierId, UUID vehicleId, UUID startArea, UUID targetArea, Money price) {
        Trip trip = new Trip();
        trip.id = UUID.randomUUID();
        trip.supplierId = Objects.requireNonNull(supplierId, "supplierId");
        trip.vehicleId = Objects.requireNonNull(vehicleId, "vehicleId");
        trip.startArea = Objects.requireNonNull(startArea, "startArea");
        trip.targetArea = Objects.requireNonNull(targetArea, "targetArea");
        trip.price = Objects.requireNonNull(price, "price");
        trip.state = TripState.initial();
        return trip;
    }

    // ── State (the only mutable part of a trip) ──────────────────────────────────

    public void activate() {
        this.state = state.activated();
    }

    public void deactivate() {
        this.state = state.deactivated();
    }

    public void remove() {
        this.state = state.removed();
    }

    /** Whether this is the trip with the given id (an identity check, not a getter). */
    public boolean hasId(UUID id) {
        return this.id.equals(id);
    }

    /** Whether this trip runs on the (supplier) vehicle with the given id. */
    public boolean hasVehicle(UUID vehicleId) {
        return this.vehicleId.equals(vehicleId);
    }

    /** Whether the trip is in the active (bookable) state. */
    public boolean isActive() {
        return state.isActive();
    }

    /** Whether the trip has been removed (its terminal state). */
    public boolean isRemoved() {
        return state.isRemoved();
    }

    /** Contribute this trip's areas (start + target) to {@code areas} — used to count a transfer's covered areas. */
    public void addAreasTo(Set<UUID> areas) {
        areas.add(startArea);
        areas.add(targetArea);
    }

    /** Contribute this trip's id to {@code ids} — lets a bulk operation report which trips it affected. */
    public void addIdTo(Collection<UUID> ids) {
        ids.add(id);
    }

    /** Value equality by the trip's selection: the same route (start + target area) on the same vehicle. */
    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Trip other)) {
            return false;
        }
        return Objects.equals(startArea, other.startArea)
                && Objects.equals(targetArea, other.targetArea)
                && Objects.equals(vehicleId, other.vehicleId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(startArea, targetArea, vehicleId);
    }
}
