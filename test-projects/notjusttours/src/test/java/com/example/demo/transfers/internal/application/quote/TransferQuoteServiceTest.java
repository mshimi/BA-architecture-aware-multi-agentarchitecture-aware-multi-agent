package com.example.demo.transfers.internal.application.quote;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.example.demo.shared.domain.money.Currency;
import com.example.demo.transferref.VehicleCategory;
import com.example.demo.transfers.internal.application.quote.TransferQuote.Leg;
import com.example.demo.transfers.internal.application.quote.TransferQuote.Option;
import com.example.demo.transfers.internal.domain.suppliertransfer.CancellationPolicy;
import com.example.demo.transfers.internal.infrastructure.external.CurrencyGateway;
import com.example.demo.transfers.internal.infrastructure.external.GeographyGateway;
import com.example.demo.transfers.internal.infrastructure.external.GeographyGateway.PlaceInfo;
import com.example.demo.transfers.internal.infrastructure.external.MarkupGateway;
import com.example.demo.transfers.internal.infrastructure.external.TransferRefGateway;
import com.example.demo.transfers.TransfersException;
import com.example.demo.transfers.internal.infrastructure.external.TransferRefGateway.ExtraInfo;
import com.example.demo.transfers.internal.queries.TransferLiveQueries;
import com.example.demo.transfers.internal.queries.TransferOptionView;
import com.example.demo.transfers.internal.web.storefront.inputs.TransferSearchInputs.Trip;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * The public storefront quote: NET price + per-supplier markup, converted to the visitor's display currency.
 * These are the first prices a customer ever sees, so the retail math is tested to the exact decimal — including
 * two pinned money defects (A5 unrounded retail, A6 NET-ordered "cheapest-first") that must not be "fixed" by
 * accident in a refactor without their tests going red.
 */
class TransferQuoteServiceTest {

    private final UUID startLocation = UUID.randomUUID();
    private final UUID targetLocation = UUID.randomUUID();
    private final UUID startArea = UUID.randomUUID();
    private final UUID targetArea = UUID.randomUUID();
    private final LocalDate travelDate = LocalDate.now().plusDays(14);
    private final LocalTime travelTime = LocalTime.of(10, 30);

    private final TransferRefGateway transferRef = mock(TransferRefGateway.class);
    private final GeographyGateway geography = mock(GeographyGateway.class);
    private final RecordingSearch search = new RecordingSearch();
    private final CurrencyGateway currencyGateway = mock(CurrencyGateway.class);
    private final MarkupGateway markupGateway = mock(MarkupGateway.class);

    private final TransferQuoteService service = new TransferQuoteService(
            transferRef, geography, search, currencyGateway, markupGateway);

    private void bothPlacesResolve() {
        when(geography.place(startLocation)).thenReturn(Optional.of(new PlaceInfo(
                startLocation, "Nile Hotel", startArea, "Airport",
                UUID.randomUUID(), "Cairo", UUID.randomUUID(), "EG", "Egypt")));
        when(geography.place(targetLocation)).thenReturn(Optional.of(new PlaceInfo(
                targetLocation, "Oasis Resort", targetArea, "Old Town",
                UUID.randomUUID(), "Cairo", UUID.randomUUID(), "EG", "Egypt")));
    }

    /** The real converter contract: from == to returns the amount unchanged (and unrounded). */
    private void conversionsPassThroughSameCurrency() {
        when(currencyGateway.convert(any(), any(), any()))
                .thenAnswer(invocation -> invocation.getArgument(0));
    }

    private TransferOptionView option(UUID supplierId, String net) {
        return new TransferOptionView(UUID.randomUUID(), supplierId, "Cairo Cars",
                "Toyota", "HiAce", VehicleCategory.VAN, 6, null,
                true, true, false, false,
                "Airport", "Old Town",
                new BigDecimal(net), Currency.USD,
                CancellationPolicy.defaults(), 365, 48, "Africa/Cairo");
    }

    private Trip oneWay() {
        return new Trip(startLocation, targetLocation, travelDate, travelTime);
    }

    private Leg soleLeg(TransferQuote quote) {
        assertThat(quote.trips()).hasSize(1);
        return quote.trips().get(0);
    }

    // ── Retail math ─────────────────────────────────────────────────────────────────

    @Test
    void theSupplierMarkupIsAppliedOnTopOfTheNetPrice() {
        bothPlacesResolve();
        conversionsPassThroughSameCurrency();
        UUID supplier = UUID.randomUUID();
        search.returns(option(supplier, "100.00"));
        when(markupGateway.transferMarkupPercents(anyList())).thenReturn(Map.of(supplier, new BigDecimal("15")));

        TransferQuote quote = service.getAllAvailableTrips(2, List.of(), List.of(oneWay()), Currency.USD);

        Option only = soleLeg(quote).options().get(0);
        assertThat(only.price().amount()).isEqualByComparingTo("115.00");
        assertThat(only.price().currency()).isEqualTo(Currency.USD);
    }

    @Test
    void aSupplierWithoutAResolvedMarkupSellsAtNet() {
        // Missing markup defaults to zero — the platform earns nothing rather than the customer being
        // overcharged by a stale/guessed percentage.
        bothPlacesResolve();
        conversionsPassThroughSameCurrency();
        search.returns(option(UUID.randomUUID(), "100.00"));
        when(markupGateway.transferMarkupPercents(anyList())).thenReturn(Map.of());

        TransferQuote quote = service.getAllAvailableTrips(2, List.of(), List.of(oneWay()), Currency.USD);

        assertThat(soleLeg(quote).options().get(0).price().amount()).isEqualByComparingTo("100.00");
    }

    @Test
    void aSameCurrencyRetailPriceIsServedUnrounded() {
        // Pins documented defect A5: retail = net + net × pct/100 is raw BigDecimal math, and the converter
        // returns the amount UNCHANGED when display currency == trip currency — so the public API serves
        // sub-cent amounts like 114.9885. Money.of would round HALF_UP to 114.99; until the fix lands, the
        // unrounded figure is the contract. Pinned, not fixed.
        bothPlacesResolve();
        conversionsPassThroughSameCurrency();
        UUID supplier = UUID.randomUUID();
        search.returns(option(supplier, "99.99"));
        when(markupGateway.transferMarkupPercents(anyList())).thenReturn(Map.of(supplier, new BigDecimal("15")));

        TransferQuote quote = service.getAllAvailableTrips(2, List.of(), List.of(oneWay()), Currency.USD);

        assertThat(soleLeg(quote).options().get(0).price().amount())
                .isEqualTo(new BigDecimal("114.9885"));
    }

    @Test
    void cheapestFirstIsStillTheNetOrderEvenWhenMarkupInvertsRetail() {
        // Pins documented defect A6: the search orders by EUR-normalized NET, but the shown price adds a
        // per-supplier markup. Here the second-listed option is cheaper at retail (100.00 < 108.00) yet stays
        // second because its NET was higher. The "cheapest-first" promise breaks exactly when suppliers have
        // different markups. Pinned so the eventual re-sort fix flips this test on purpose.
        bothPlacesResolve();
        conversionsPassThroughSameCurrency();
        UUID highMarkupSupplier = UUID.randomUUID();
        UUID zeroMarkupSupplier = UUID.randomUUID();
        TransferOptionView cheapNet = option(highMarkupSupplier, "90.00");   // retail 108.00
        TransferOptionView cheapRetail = option(zeroMarkupSupplier, "100.00"); // retail 100.00
        search.returns(cheapNet, cheapRetail); // repository order: by NET base ascending
        when(markupGateway.transferMarkupPercents(anyList())).thenReturn(Map.of(
                highMarkupSupplier, new BigDecimal("20"),
                zeroMarkupSupplier, BigDecimal.ZERO));

        TransferQuote quote = service.getAllAvailableTrips(2, List.of(), List.of(oneWay()), Currency.USD);

        List<Option> options = soleLeg(quote).options();
        assertThat(options.get(0).price().amount()).isEqualByComparingTo("108.00");
        assertThat(options.get(1).price().amount()).isEqualByComparingTo("100.00");
    }

    // ── Capacity sizing ─────────────────────────────────────────────────────────────

    @Test
    void extrasPaxWeightIsAddedAndRoundedUpIntoTheSearchedSeatCount() {
        // The seat count is what the SQL filters vehicles by — an off-by-one here either hides bookable vans
        // or offers a 4-seater to a party that won't fit at the kerb.
        bothPlacesResolve();
        conversionsPassThroughSameCurrency();
        when(markupGateway.transferMarkupPercents(anyList())).thenReturn(Map.of());
        UUID childSeat = UUID.randomUUID();
        when(transferRef.extra(childSeat)).thenReturn(Optional.of(new ExtraInfo(childSeat, 1.2, true)));

        service.getAllAvailableTrips(2, List.of(childSeat), List.of(oneWay()), Currency.USD);

        assertThat(search.lastPax).isEqualTo(4); // ceil(2 + 1.2)
    }

    @Test
    void anUnknownExtraFailsTheSearchRatherThanShrinkingTheVehicle() {
        // This used to be skipped, which is the dangerous direction: dropping an extra LOWERS the seat count,
        // so smaller vehicles qualify and the traveller is offered a car with no room for what they declared.
        // Refusing is the only answer that does not quietly under-size the journey.
        bothPlacesResolve();
        conversionsPassThroughSameCurrency();
        when(markupGateway.transferMarkupPercents(anyList())).thenReturn(Map.of());
        UUID vanished = UUID.randomUUID();
        when(transferRef.extra(vanished)).thenReturn(Optional.empty());

        assertThatThrownBy(() ->
                service.getAllAvailableTrips(3, List.of(vanished), List.of(oneWay()), Currency.USD))
                .isInstanceOf(TransfersException.UnknownTransferExtra.class);
    }

    @Test
    void aWithdrawnExtraIsStillHonouredSoTheVehicleKeepsItsRoom() {
        // Filtering to active here is the obvious change and the wrong one. Somebody who selected a wheelchair
        // space in a tab opened before an admin retired it must not be silently handed a car that cannot take
        // it — withdrawing stops an extra being OFFERED, it does not shrink a journey already being priced.
        bothPlacesResolve();
        conversionsPassThroughSameCurrency();
        when(markupGateway.transferMarkupPercents(anyList())).thenReturn(Map.of());
        UUID wheelchair = UUID.randomUUID();
        when(transferRef.extra(wheelchair)).thenReturn(Optional.of(new ExtraInfo(wheelchair, 1, false)));

        service.getAllAvailableTrips(2, List.of(wheelchair), List.of(oneWay()), Currency.USD);

        assertThat(search.lastPax).isEqualTo(3);
    }

    @Test
    void repeatingAnExtraCountsItTwice() {
        // The storefront sends one id per unit, so two child seats must size the vehicle for two.
        bothPlacesResolve();
        conversionsPassThroughSameCurrency();
        when(markupGateway.transferMarkupPercents(anyList())).thenReturn(Map.of());
        UUID childSeat = UUID.randomUUID();
        when(transferRef.extra(childSeat)).thenReturn(Optional.of(new ExtraInfo(childSeat, 1, true)));

        service.getAllAvailableTrips(2, List.of(childSeat, childSeat), List.of(oneWay()), Currency.USD);

        assertThat(search.lastPax).isEqualTo(4);
    }

    @Test
    void theSearchIsPinnedToTheTripsPickupDateAndHour() {
        // Hour-precise release checking is the point of carrying the time; collapsing to midnight would let a
        // same-day 23:00 pickup slip past a 24h release lead.
        bothPlacesResolve();
        conversionsPassThroughSameCurrency();
        when(markupGateway.transferMarkupPercents(anyList())).thenReturn(Map.of());

        service.getAllAvailableTrips(2, List.of(), List.of(oneWay()), Currency.USD);

        assertThat(search.lastPickupAt).isEqualTo(travelDate.atTime(travelTime));
        assertThat(search.lastStartArea).isEqualTo(startArea);
        assertThat(search.lastTargetArea).isEqualTo(targetArea);
    }

    // ── Unresolved places ───────────────────────────────────────────────────────────

    @Test
    void anUnresolvableHotelYieldsAnEmptyLegThatEchoesTheRequestedId() {
        // The leg still appears (the response mirrors the request shape), but with no options and the raw id
        // echoed back so the client can show WHICH location failed.
        when(geography.place(startLocation)).thenReturn(Optional.empty());
        when(geography.place(targetLocation)).thenReturn(Optional.of(new PlaceInfo(
                targetLocation, "Oasis Resort", targetArea, "Old Town",
                UUID.randomUUID(), "Cairo", UUID.randomUUID(), "EG", "Egypt")));

        TransferQuote quote = service.getAllAvailableTrips(2, List.of(), List.of(oneWay()), Currency.USD);

        Leg leg = soleLeg(quote);
        assertThat(leg.options()).isEmpty();
        assertThat(leg.startHotel().id()).isEqualTo(startLocation);
        assertThat(leg.startHotel().name()).isNull();
        assertThat(leg.targetHotel().name()).isEqualTo("Oasis Resort");
        assertThat(leg.targetHotel().area().name()).isEqualTo("Old Town");
        assertThat(search.invocations).isZero(); // nothing to search without both areas
    }

    @Test
    void aJourneyWithNoTripsQuotesNoLegs() {
        TransferQuote quote = service.getAllAvailableTrips(2, List.of(), List.of(), Currency.USD);

        assertThat(quote.trips()).isEmpty();
    }

    /** Records the search arguments and returns a scripted result — the FIFO of the storefront search. */
    private static class RecordingSearch implements TransferLiveQueries {

        private final List<TransferOptionView> results = new ArrayList<>();
        int invocations;
        int lastPax;
        UUID lastStartArea;
        UUID lastTargetArea;
        LocalDateTime lastPickupAt;

        void returns(TransferOptionView... options) {
            results.clear();
            results.addAll(List.of(options));
        }

        @Override
        public List<TransferOptionView> search(UUID startArea, UUID targetArea, int pax, LocalDateTime pickupAt) {
            invocations++;
            lastStartArea = startArea;
            lastTargetArea = targetArea;
            lastPax = pax;
            lastPickupAt = pickupAt;
            return List.copyOf(results);
        }
    }
}
