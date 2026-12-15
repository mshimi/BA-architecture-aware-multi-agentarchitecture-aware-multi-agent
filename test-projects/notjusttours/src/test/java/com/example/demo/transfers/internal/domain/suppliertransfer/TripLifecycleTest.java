package com.example.demo.transfers.internal.domain.suppliertransfer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.domain.money.Money;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * The trip state machine and the value equality that duplicate detection rides on.
 *
 * <p>Trips are soft-deleted: {@code REMOVED} rows stay in the database (filtered out on reload by
 * {@code @SQLRestriction}), so {@code REMOVED} being a guarded terminal state is what keeps a "deleted" trip from
 * quietly coming back to life — and back on sale — through a later activate call.
 */
class TripLifecycleTest {

    private final UUID supplierId = UUID.randomUUID();
    private final UUID vehicleId = UUID.randomUUID();
    private final UUID startArea = UUID.randomUUID();
    private final UUID targetArea = UUID.randomUUID();

    private Trip trip() {
        return Trip.registerTrip(supplierId, vehicleId, startArea, targetArea,
                Money.of(new BigDecimal("100.00"), Currency.EUR));
    }

    // ── State machine ───────────────────────────────────────────────────────────────

    @Test
    void aFreshlyRegisteredTripIsInactiveNotBookable() {
        // TripState.initial() is INACTIVE — a new trip must be explicitly activated before it can sell.
        // (The Trip field Javadoc says "starts DRAFT"; there is no DRAFT trip state — documented drift D7.)
        Trip trip = trip();

        assertThat(trip.isActive()).isFalse();
        assertThat(trip.isRemoved()).isFalse();
    }

    @Test
    void anInactiveTripCanBeActivatedAndTakenOfflineAgain() {
        Trip trip = trip();

        trip.activate();
        assertThat(trip.isActive()).isTrue();

        trip.deactivate();
        assertThat(trip.isActive()).isFalse();
    }

    @Test
    void aRemovedTripCanNeverBeReactivated() {
        // REMOVED is terminal. The row survives in the DB for history; if activate could leave REMOVED, a
        // soft-deleted trip could be resurrected and end up publicly bookable again.
        Trip trip = trip();
        trip.remove();

        assertThatThrownBy(trip::activate).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(trip::deactivate).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void removingATripTwiceIsIdempotent() {
        // Cascades (retireVehicle, currency change) may sweep a trip that is already removed; the second
        // removal must be a no-op, not an error, or bulk operations become order-sensitive.
        Trip trip = trip();
        trip.remove();
        trip.remove();

        assertThat(trip.isRemoved()).isTrue();
    }

    @Test
    void anActiveTripCanBeRemovedDirectly() {
        Trip trip = trip();
        trip.activate();

        trip.remove();

        assertThat(trip.isRemoved()).isTrue();
        assertThat(trip.isActive()).isFalse();
    }

    // ── Value equality (duplicate-selection detection) ──────────────────────────────

    @Test
    void tripsWithTheSameRouteAndVehicleAreEqualWhateverTheirPrice() {
        // Equality is by selection (route + vehicle) so Trips.addTrip can reject a duplicate offer — the same
        // journey on the same vehicle at a different price is still the same sellable thing, not a new one.
        Trip cheap = Trip.registerTrip(supplierId, vehicleId, startArea, targetArea,
                Money.of(new BigDecimal("50.00"), Currency.EUR));
        Trip expensive = Trip.registerTrip(supplierId, vehicleId, startArea, targetArea,
                Money.of(new BigDecimal("500.00"), Currency.EUR));

        assertThat(cheap).isEqualTo(expensive);
        assertThat(cheap).hasSameHashCodeAs(expensive);
    }

    @Test
    void theReverseDirectionIsADifferentTrip() {
        // A → B and B → A are separately priced offers (a round trip registers both legs).
        Trip outbound = trip();
        Trip inbound = Trip.registerTrip(supplierId, vehicleId, targetArea, startArea,
                Money.of(new BigDecimal("100.00"), Currency.EUR));

        assertThat(outbound).isNotEqualTo(inbound);
    }

    @Test
    void theSameRouteOnAnotherVehicleIsADifferentTrip() {
        Trip onVan = trip();
        Trip onBus = Trip.registerTrip(supplierId, UUID.randomUUID(), startArea, targetArea,
                Money.of(new BigDecimal("100.00"), Currency.EUR));

        assertThat(onVan).isNotEqualTo(onBus);
    }
}
