package com.example.demo.transfers.internal.domain.live;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.domain.money.Money;
import com.example.demo.transferref.VehicleCategory;
import com.example.demo.transfers.internal.domain.suppliertransfer.CancellationPolicy;
import com.example.demo.transfers.internal.domain.vehicle.VehicleFeatures;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * The {@code transfer_lives} projection row. A row's existence in state {@code LIVE} is the public-visibility
 * predicate — whatever is LIVE is searchable, quotable and add-to-cart-able — so the lifecycle rules matter
 * commercially: one LIVE row per trip (the duplicate-LIVE race, review finding I1, is guarded in the DB by a
 * partial unique index; here we pin the domain side the application relies on), append-only history
 * ({@code LIVE → REMOVED} only), and an idempotent take-off-sale for at-least-once event delivery.
 *
 * <p>The row has no getters (the read side projects columns directly), so state is read reflectively — the same
 * concession the aggregate tests make for {@code domainEvents()}.
 */
class TransferLiveTest {

    private final UUID tripId = UUID.randomUUID();
    private final UUID supplierId = UUID.randomUUID();
    private final UUID supplierVehicleId = UUID.randomUUID();
    private final UUID referenceVehicleId = UUID.randomUUID();
    private final UUID startArea = UUID.randomUUID();
    private final UUID targetArea = UUID.randomUUID();
    // one policy instance for the whole test — defaults() mints a fresh id per call, and the row must carry
    // exactly the policy it was snapshotted with (the frozen customer promise), so identity matters here
    private final CancellationPolicy policy = CancellationPolicy.defaults();

    private TransferLiveSnapshot snapshot(String supplierName, int maxPax, String priceAmount) {
        return new TransferLiveSnapshot(
                supplierId, supplierName,
                supplierVehicleId, referenceVehicleId,
                "Toyota", "HiAce", VehicleCategory.VAN,
                maxPax, null, VehicleFeatures.of(true, true, false, false),
                startArea, "Airport", targetArea, "Old Town",
                Money.of(new BigDecimal(priceAmount), Currency.USD),
                Money.of(new BigDecimal(priceAmount), Currency.EUR),
                policy, 365, 48, "Africa/Cairo");
    }

    private static Object field(TransferLive live, String name) {
        return ReflectionTestUtils.getField(live, name);
    }

    // ── create ──────────────────────────────────────────────────────────────────────

    @Test
    void aFreshRowIsLiveImmediatelyWithItsGoLiveInstantStamped() {
        TransferLive live = TransferLive.create(tripId, snapshot("Cairo Cars", 4, "100.00"));

        assertThat(field(live, "state")).isEqualTo(TransferLiveState.LIVE);
        assertThat(field(live, "tripId")).isEqualTo(tripId);
        assertThat((Instant) field(live, "liveAt")).isNotNull();
        assertThat(field(live, "removedAt")).isNull();
    }

    @Test
    void createCopiesTheWholeSnapshotOntoTheRow() {
        // The row is the storefront's only source — anything not copied here simply doesn't exist publicly.
        TransferLive live = TransferLive.create(tripId, snapshot("Cairo Cars", 4, "100.00"));

        assertThat(field(live, "supplierName")).isEqualTo("Cairo Cars");
        assertThat(field(live, "maxPax")).isEqualTo(4);
        assertThat(field(live, "price")).isEqualTo(Money.of(new BigDecimal("100.00"), Currency.USD));
        assertThat(field(live, "priceBase")).isEqualTo(Money.of(new BigDecimal("100.00"), Currency.EUR));
        assertThat(field(live, "vehicleMake")).isEqualTo("Toyota");
        assertThat(field(live, "startAreaName")).isEqualTo("Airport");
        assertThat(field(live, "cancellationPolicy")).isEqualTo(policy);
        assertThat(field(live, "horizonDays")).isEqualTo(365);
        assertThat(field(live, "releaseHours")).isEqualTo(48);
    }

    @Test
    void aRowCannotBeMintedWithoutItsTrip() {
        assertThatThrownBy(() -> TransferLive.create(null, snapshot("Cairo Cars", 4, "100.00")))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    void everyMintGetsItsOwnSurrogateIdentity() {
        // History is append-only: a trip that goes live again after removal gets a FRESH row. The surrogate id
        // is what lets many REMOVED rows coexist beside the single LIVE one.
        TransferLive first = TransferLive.create(tripId, snapshot("Cairo Cars", 4, "100.00"));
        TransferLive second = TransferLive.create(tripId, snapshot("Cairo Cars", 4, "100.00"));

        assertThat(field(first, "id")).isNotEqualTo(field(second, "id"));
    }

    // ── refresh ─────────────────────────────────────────────────────────────────────

    @Test
    void refreshUpdatesTheDenormalizedDataButNeverTheIdentityOrLifecycle() {
        // Refresh exists so a rename / capacity change reaches the storefront without minting a second row —
        // minting instead of refreshing is exactly the duplicate-LIVE race (I1).
        TransferLive live = TransferLive.create(tripId, snapshot("Cairo Cars", 4, "100.00"));
        Object id = field(live, "id");
        Instant liveAt = (Instant) field(live, "liveAt");

        live.refresh(snapshot("Cairo Cars & Co", 7, "100.00"));

        assertThat(field(live, "supplierName")).isEqualTo("Cairo Cars & Co");
        assertThat(field(live, "maxPax")).isEqualTo(7);
        assertThat(field(live, "id")).isEqualTo(id);
        assertThat(field(live, "tripId")).isEqualTo(tripId);
        assertThat(field(live, "state")).isEqualTo(TransferLiveState.LIVE);
        assertThat(field(live, "liveAt")).isEqualTo(liveAt);
    }

    // ── takeOffSale ─────────────────────────────────────────────────────────────────

    @Test
    void takingARowOffSaleIsOneWayAndStampsWhen() {
        TransferLive live = TransferLive.create(tripId, snapshot("Cairo Cars", 4, "100.00"));

        live.takeOffSale();

        assertThat(field(live, "state")).isEqualTo(TransferLiveState.REMOVED);
        assertThat((Instant) field(live, "removedAt")).isNotNull();
    }

    @Test
    void takingARowOffSaleTwiceKeepsTheOriginalRemovalInstant() {
        // Events are delivered at-least-once and the daily sweep re-visits rows; a second takeOffSale must be
        // a pure no-op or the audit trail's removal time would drift with every redelivery.
        TransferLive live = TransferLive.create(tripId, snapshot("Cairo Cars", 4, "100.00"));
        live.takeOffSale();
        Instant firstRemovedAt = (Instant) field(live, "removedAt");

        live.takeOffSale();

        assertThat(field(live, "removedAt")).isEqualTo(firstRemovedAt);
        assertThat(field(live, "state")).isEqualTo(TransferLiveState.REMOVED);
    }
}
