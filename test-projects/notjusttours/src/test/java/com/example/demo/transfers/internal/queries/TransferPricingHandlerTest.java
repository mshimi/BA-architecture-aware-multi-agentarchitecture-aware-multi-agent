package com.example.demo.transfers.internal.queries;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.example.demo.shared.domain.Result;
import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.domain.money.Money;
import com.example.demo.transferref.VehicleCategory;
import com.example.demo.transfers.TransferPricing;
import com.example.demo.transfers.TransferPricing.Failure;
import com.example.demo.transfers.TransferPricing.Quote;
import com.example.demo.transfers.internal.domain.live.TransferLiveState;
import com.example.demo.transfers.internal.domain.suppliertransfer.CancellationPolicy;
import com.example.demo.transfers.internal.domain.suppliertransfer.CancellationTier;
import com.example.demo.transfers.internal.infrastructure.external.TransferRefGateway;
import com.example.demo.transfers.internal.infrastructure.external.TransferRefGateway.ExtraInfo;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * The public pricing SPI — the numbers the cart module freezes onto cart items and orders. This is the
 * booking-path re-validation of an untrusted client: the trip must still be LIVE, the pickup must sit inside the
 * booking window, and the vehicle must seat the party. A regression here writes wrong money into carts.
 *
 * <p>The window check judges against BUSINESS wall time (Hurghada) read from the injected clock, so the
 * clock is FIXED here and every pickup is phrased relative to {@code now()} — the business now, not the
 * machine's. Phrasing them with {@code LocalDateTime.now()} made the horizon tests lie for the hour(s)
 * around midnight in which Cairo is already on the next calendar day and the server is not.
 */
class TransferPricingHandlerTest {

    private static final java.time.Clock FIXED =
            java.time.Clock.fixed(java.time.Instant.parse("2026-06-15T10:00:00Z"), java.time.ZoneOffset.UTC);

    private final UUID tripId = UUID.randomUUID();
    private final UUID supplierId = UUID.randomUUID();
    private final CancellationPolicy policy = CancellationPolicy.defaults();

    private final FakeSearchRepository rows = new FakeSearchRepository();
    private final TransferRefGateway transferRef = mock(TransferRefGateway.class);
    private final TransferPricing pricing = new TransferPricingHandler(rows, transferRef, FIXED);

    /** The moment the handler judges windows from — business wall time, off the same fixed clock. */
    private static LocalDateTime now() {
        return com.example.demo.shared.domain.time.BusinessTime.now(FIXED);
    }

    /** A LIVE row for {@code tripId}: 4 seats, 48h release, 365d horizon, 100.00 USD NET. */
    private TransferOptionView liveRow(int maxPax, int horizonDays, int releaseHours, String price,
            CancellationPolicy cancellationPolicy) {
        return new TransferOptionView(tripId, supplierId, "Cairo Cars",
                "Toyota", "HiAce", VehicleCategory.VAN, maxPax, null,
                true, true, false, false,
                "Airport", "Old Town",
                new BigDecimal(price), Currency.USD,
                cancellationPolicy, horizonDays, releaseHours, "Africa/Cairo");
    }

    private void live(TransferOptionView row) {
        rows.rows.add(row);
    }

    private static LocalDateTime safelyInsideTheWindow() {
        return now().plusDays(7);
    }

    // ── Liveness ────────────────────────────────────────────────────────────────────

    @Test
    void aTripWithoutALiveRowCannotBePriced() {
        // NOT_LIVE covers both "never existed" and "taken off sale" — either way the cart must not freeze a
        // price for something the storefront no longer sells.
        Result<Quote, Failure> result = pricing.quote(tripId, safelyInsideTheWindow(), 2, List.of());

        assertThat(result.isFailure()).isTrue();
        result.fold(quote -> null, failure -> assertThat(failure).isEqualTo(Failure.NOT_LIVE));
    }

    // ── Booking window ──────────────────────────────────────────────────────────────

    @Test
    void aPickupInsideTheReleaseLeadIsRejected() {
        // 48h release means the supplier needs two days' notice; a pickup 24h out cannot be operated.
        live(liveRow(4, 365, 48, "100.00", policy));

        Result<Quote, Failure> result = pricing.quote(tripId, now().plusHours(24), 2, List.of());

        result.fold(quote -> null, failure -> assertThat(failure).isEqualTo(Failure.OUTSIDE_BOOKING_WINDOW));
        assertThat(result.isFailure()).isTrue();
    }

    @Test
    void aPickupBeyondTheHorizonIsRejected() {
        live(liveRow(4, 30, 0, "100.00", policy));

        Result<Quote, Failure> result = pricing.quote(tripId, now().plusDays(31), 2, List.of());

        result.fold(quote -> null, failure -> assertThat(failure).isEqualTo(Failure.OUTSIDE_BOOKING_WINDOW));
        assertThat(result.isFailure()).isTrue();
    }

    @Test
    void aPickupOnTheLastHorizonDayIsStillBookable() {
        // The horizon is inclusive of its last day (date comparison, not instant comparison) — a 30-day
        // horizon sells day 30.
        live(liveRow(4, 30, 0, "100.00", policy));

        Result<Quote, Failure> result =
                pricing.quote(tripId, now().plusDays(30).withHour(12), 2, List.of());

        assertThat(result.isSuccess()).isTrue();
    }

    @Test
    void aNullPickupSkipsTheWindowCheckEntirely() {
        // Pins documented defect Q2: the SPI accepts a null pickupAt and quotes without any window check, so a
        // caller that forgets the pickup gets a price for a trip that may not be operable. The cart module is
        // currently the only consumer; this pin keeps the contract hole visible until it is closed on the
        // transfers side. Pinned, not fixed.
        live(liveRow(4, 30, 48, "100.00", policy));

        Result<Quote, Failure> result = pricing.quote(tripId, null, 2, List.of());

        assertThat(result.isSuccess()).isTrue();
    }

    // ── Capacity ────────────────────────────────────────────────────────────────────

    @Test
    void thePartyMayFillTheVehicleExactly() {
        live(liveRow(4, 365, 0, "100.00", policy));

        assertThat(pricing.quote(tripId, safelyInsideTheWindow(), 4, List.of()).isSuccess()).isTrue();
    }

    @Test
    void onePassengerTooManyIsRejected() {
        live(liveRow(4, 365, 0, "100.00", policy));

        Result<Quote, Failure> result = pricing.quote(tripId, safelyInsideTheWindow(), 5, List.of());

        result.fold(quote -> null, failure -> assertThat(failure).isEqualTo(Failure.INSUFFICIENT_CAPACITY));
        assertThat(result.isFailure()).isTrue();
    }

    @Test
    void extrasConsumeSeatsByTheirPaxWeightRoundedUpTogether() {
        // A child seat weighing 0.5 pushes a full party of 4 over a 4-seater: ceil(4 + 0.5) = 5. The ceil is
        // applied to the SUM — two 0.25 extras with 3 passengers is ceil(3.5) = 4 and still fits.
        live(liveRow(4, 365, 0, "100.00", policy));
        UUID childSeat = UUID.randomUUID();
        UUID smallBag = UUID.randomUUID();
        UUID otherBag = UUID.randomUUID();
        when(transferRef.extra(childSeat)).thenReturn(Optional.of(new ExtraInfo(childSeat, 0.5, true)));
        when(transferRef.extra(smallBag)).thenReturn(Optional.of(new ExtraInfo(smallBag, 0.25, true)));
        when(transferRef.extra(otherBag)).thenReturn(Optional.of(new ExtraInfo(otherBag, 0.25, true)));

        Result<Quote, Failure> overloaded = pricing.quote(tripId, safelyInsideTheWindow(), 4, List.of(childSeat));
        Result<Quote, Failure> fitting =
                pricing.quote(tripId, safelyInsideTheWindow(), 3, List.of(smallBag, otherBag));

        assertThat(overloaded.isFailure()).isTrue();
        overloaded.fold(quote -> null, failure -> assertThat(failure).isEqualTo(Failure.INSUFFICIENT_CAPACITY));
        assertThat(fitting.isSuccess()).isTrue();
    }

    @Test
    void unknownExtraIdsWeighNothing() {
        // Unknown ids are skipped rather than failing the quote — an extra deleted between search and booking
        // must not block the booking, it just stops consuming a seat.
        live(liveRow(4, 365, 0, "100.00", policy));
        UUID vanished = UUID.randomUUID();
        when(transferRef.extra(vanished)).thenReturn(Optional.empty());

        assertThat(pricing.quote(tripId, safelyInsideTheWindow(), 4, List.of(vanished)).isSuccess()).isTrue();
    }

    // ── Quote mapping (what the cart freezes) ───────────────────────────────────────

    @Test
    void theQuoteCarriesTheNetPriceInTheTripsOwnCurrency() {
        // This is the supplier NET figure — the caller applies markup itself. Minting it as Money in the row's
        // currency is what keeps the frozen cart figure attached to the right currency.
        live(liveRow(4, 365, 0, "100.00", policy));

        Quote quote = pricing.quote(tripId, safelyInsideTheWindow(), 2, List.of()).getSuccess().orElseThrow();

        assertThat(quote.net()).isEqualTo(Money.of(new BigDecimal("100.00"), Currency.USD));
        assertThat(quote.currency()).isEqualTo(Currency.USD);
        assertThat(quote.tripId()).isEqualTo(tripId);
        assertThat(quote.supplierId()).isEqualTo(supplierId);
        assertThat(quote.horizonDays()).isEqualTo(365);
        assertThat(quote.releaseHours()).isZero();
    }

    @Test
    void theCancellationPolicyIsFrozenTierByTier() {
        // The frozen tiers are the refund promise the customer can later hold the platform to.
        CancellationPolicy custom = CancellationPolicy.create("Strict", null, List.of(
                new CancellationTier(72, 80, 0), new CancellationTier(24, 20, 1)));
        live(liveRow(4, 365, 0, "100.00", custom));

        Quote quote = pricing.quote(tripId, safelyInsideTheWindow(), 2, List.of()).getSuccess().orElseThrow();

        assertThat(quote.cancellation().id()).isEqualTo(custom.id());
        assertThat(quote.cancellation().name()).isEqualTo("Strict");
        assertThat(quote.cancellation().tiers()).containsExactly(
                new Quote.Cancellation.Tier(72, 80),
                new Quote.Cancellation.Tier(24, 20));
    }

    @Test
    void aRowWithoutAPolicyQuotesWithNullCancellation() {
        live(liveRow(4, 365, 0, "100.00", null));

        Quote quote = pricing.quote(tripId, safelyInsideTheWindow(), 2, List.of()).getSuccess().orElseThrow();

        assertThat(quote.cancellation()).isNull();
    }

    @Test
    void aRowWithoutAVehicleCategoryQuotesWithNullCategoryName() {
        live(new TransferOptionView(tripId, supplierId, "Cairo Cars",
                "Toyota", "HiAce", null, 4, null,
                true, true, false, false,
                "Airport", "Old Town",
                new BigDecimal("100.00"), Currency.USD, policy, 365, 0, "Africa/Cairo"));

        Quote quote = pricing.quote(tripId, safelyInsideTheWindow(), 2, List.of()).getSuccess().orElseThrow();

        assertThat(quote.vehicle().category()).isNull();
        assertThat(quote.vehicle().make()).isEqualTo("Toyota");
    }

    /** LIVE rows keyed by trip id — mirrors the real repository's "at most one LIVE row per trip" lookup. */
    private static class FakeSearchRepository implements TransferLiveSearchRepository {

        final List<TransferOptionView> rows = new ArrayList<>();

        @Override
        public List<TransferOptionView> search(UUID startArea, UUID targetArea, int pax,
                TransferLiveState state) {
            throw new UnsupportedOperationException("the pricing handler never searches");
        }

        @Override
        public Optional<TransferOptionView> findByTripId(UUID tripId, TransferLiveState state) {
            if (state != TransferLiveState.LIVE) {
                return Optional.empty();
            }
            return rows.stream().filter(row -> row.tripId().equals(tripId)).findFirst();
        }
    }
}
