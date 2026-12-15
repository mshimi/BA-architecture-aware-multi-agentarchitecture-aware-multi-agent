package com.example.demo.fulfilment.internal.queries.customer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.example.demo.fulfilment.internal.application.factory.ExcursionSnapshotAssembler;
import com.example.demo.fulfilment.internal.domain.agreement.AgreementStatus;
import com.example.demo.fulfilment.internal.domain.agreement.Booking;
import com.example.demo.fulfilment.internal.domain.agreement.BookingReference;
import com.example.demo.fulfilment.internal.domain.agreement.BookingRepository;
import com.example.demo.fulfilment.internal.domain.agreement.Payment;
import com.example.demo.fulfilment.internal.domain.cancellation.ActorRole;
import com.example.demo.fulfilment.internal.domain.cancellation.Cancellation;
import com.example.demo.fulfilment.internal.domain.cancellation.CancellationPolicy;
import com.example.demo.fulfilment.internal.domain.cancellation.CancellationReason;
import com.example.demo.fulfilment.internal.domain.cancellation.CancellationRequest;
import com.example.demo.fulfilment.internal.domain.excursion.ExcursionBooking;
import com.example.demo.fulfilment.internal.domain.excursion.ExcursionRef;
import com.example.demo.fulfilment.internal.domain.excursion.ExcursionSnapshot;
import com.example.demo.fulfilment.internal.domain.excursion.MeetingPoint;
import com.example.demo.fulfilment.internal.domain.excursion.Pickup;
import com.example.demo.fulfilment.internal.domain.excursion.Schedule;
import com.example.demo.fulfilment.internal.domain.excursion.Trip;
import com.example.demo.fulfilment.internal.domain.excursion.TripBreakdown;
import com.example.demo.fulfilment.internal.domain.lifecycle.CustomerState;
import com.example.demo.fulfilment.internal.domain.money.Cost;
import com.example.demo.fulfilment.internal.domain.money.MarkedUpPrice;
import com.example.demo.fulfilment.internal.domain.money.Sales;
import com.example.demo.fulfilment.internal.domain.service.BookingFields;
import com.example.demo.fulfilment.internal.domain.service.LocationType;
import com.example.demo.fulfilment.internal.domain.service.Party;
import com.example.demo.fulfilment.internal.domain.service.PickupTime;
import com.example.demo.fulfilment.internal.domain.service.Place;
import com.example.demo.fulfilment.internal.domain.transfer.FlightDetails;
import com.example.demo.fulfilment.internal.domain.transfer.Ride;
import com.example.demo.fulfilment.internal.domain.transfer.Rides;
import com.example.demo.fulfilment.internal.domain.transfer.TransferBooking;
import com.example.demo.fulfilment.internal.domain.transfer.Vehicle;
import com.example.demo.language.Language;
import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.domain.money.Money;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * The customer read, mapped from real aggregates — the judgements the frontend must never make, verified
 * where they are made: the masked no-show, the withheld reason, the decided capabilities, and the sales-only
 * money. Everything is built through the same builders the minting factory uses, against a fixed clock.
 */
class CustomerBookingMapperTest {

    /** A moment well before every departure in these tests, so "still ahead" is never a race. */
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-08-09T10:00:00Z"), ZoneOffset.UTC);

    private static final UUID OWNER = UUID.randomUUID();
    private static final Instant BOOKED_AT = Instant.parse("2026-08-01T09:00:00Z");
    private static final LocalDateTime DEPARTURE = LocalDateTime.of(2026, 9, 8, 9, 0);

    private final CustomerBookingMapper mapper =
            new CustomerBookingMapper(CLOCK, new ExcursionSnapshotAssembler(null, null));

    private static Translated<String> t(String english) {
        return new Translated<>(Map.of(Language.ENGLISH, english));
    }

    private static Money usd(String amount) {
        return Money.of(new BigDecimal(amount), Currency.USD);
    }

    // ── building blocks ──────────────────────────────────────────────────────────────────────

    /** The two rungs of {@link #policy()}, named so a settlement can point at the one that decided it. */
    private static final UUID FIFTY = UUID.randomUUID();
    private static final UUID HUNDRED = UUID.randomUUID();

    /** A moment inside the 50% rung: the 100% rung (until departure − 48h) has closed, 50% (− 24h) is open. */
    private static final LocalDateTime INSIDE_FIFTY = DEPARTURE.minusHours(30);

    private static CancellationPolicy policy() {
        return CancellationPolicy.of(UUID.randomUUID(), "Flexible", List.of(
                CancellationPolicy.Tier.of(FIFTY, 24, DEPARTURE.minusHours(24), 50),
                CancellationPolicy.Tier.of(HUNDRED, 48, DEPARTURE.minusHours(48), 100)));
    }

    private static Sales usdSales(String amount) {
        return Sales.of(Currency.USD, new BigDecimal(amount), null);
    }

    /** A settlement record as the domain writes one: who, why, the tier, and the customer's two figures. */
    private static Cancellation settled(ActorRole role, CancellationReason reason, UUID tierId,
            String kept, String refunded) {
        return Cancellation.of(Instant.parse("2026-08-05T08:00:00Z"), OWNER, role, reason, null, null, tierId,
                false, usdSales(kept), null, usdSales(refunded), null);
    }

    /** The customer's own request, as {@code CancelExcursionBookingUseCase} builds it. */
    private static CancellationRequest customerRequest() {
        return new CancellationRequest(Instant.parse("2026-08-10T08:00:00Z"), OWNER, ActorRole.CUSTOMER,
                CancellationReason.CUSTOMER_REQUEST, null, null);
    }

    private static ExcursionSnapshot snapshot() {
        return ExcursionSnapshot.builder()
                .title(t("Sunset Cruise"))
                .kind(ExcursionSnapshot.Kind.SHARED)
                .shortDescription(t("An evening on the water"))
                .itinerary(List.of(new ExcursionSnapshot.ItineraryStep(t("Board"), t("Meet the crew"))))
                .meetingPointDescription(t("The old jetty"))
                .meetingPointAddress("Old Marina 9")
                .coverImageId(UUID.randomUUID())
                .durationMinutes(300)
                .cityName(t("Hurghada"))
                .countryName(t("Egypt"))
                .pickupRequirement(ExcursionSnapshot.PickupRequirement.OPTIONAL)
                .frozenAt(BOOKED_AT)
                .build();
    }

    private static BookingFields fields() {
        return BookingFields.of(
                BookingFields.AmendmentRule.of(BookingFields.AmendmentRule.Policy.ALLOWED, 24),
                List.of(BookingFields.Field.of("full_name", t("Full name"), BookingFields.FieldType.TEXT,
                        List.of(), true, BookingFields.Scope.PER_TRAVELLER,
                        List.of(BookingFields.Answer.of(0, "Max Mustermann")))));
    }

    private static Trip confirmedTrip() {
        return Trip.builder()
                .id(UUID.randomUUID())
                .excursionRef(ExcursionRef.of(UUID.randomUUID(), "sunset-cruise", UUID.randomUUID()))
                .customerState(CustomerState.of(CustomerState.Status.CONFIRMED, BOOKED_AT, null, null))
                .schedule(Schedule.of(DEPARTURE.toLocalDate(), "09:00", DEPARTURE, "Africa/Cairo"))
                .party(Party.of(2, List.of(6)))
                .cancellationPolicy(policy())
                .totalSales(Sales.of(Currency.USD, new BigDecimal("100.00"), null))
                .tripBreakdown(TripBreakdown.of(
                        List.of(TripBreakdown.PaxLine.of(TripBreakdown.PaxType.ADULT, null,
                                        MarkedUpPrice.of(null, null, null, usd("60.00"))),
                                TripBreakdown.PaxLine.of(TripBreakdown.PaxType.CHILD, 6,
                                        MarkedUpPrice.of(null, null, null, usd("35.00")))),
                        MarkedUpPrice.of(null, null, null, usd("5.00")),
                        usd("90.00")))
                .bookingFields(fields())
                .excursionSnapshot(snapshot())
                .meetingPoint(MeetingPoint.of(t("The new jetty"), "New Marina 1"))
                .pickup(Pickup.builder()
                        .location(Place.of(UUID.randomUUID(), t("Hilton Plaza"), LocationType.HOTEL,
                                UUID.randomUUID()))
                        .pickupTimeState(PickupTime.pending(BOOKED_AT))
                        .sales(Sales.of(Currency.USD, new BigDecimal("10.00"), null))
                        .build())
                .build();
    }

    private static ExcursionBooking excursionBooking(Trip trip) {
        return ExcursionBooking.builder()
                .id(UUID.randomUUID())
                .reference(BookingReference.of("BKG-EXCTST"))
                .ownerId(OWNER)
                .agreementStatus(AgreementStatus.LIVE)
                .createdAt(BOOKED_AT)
                .payments(List.of(
                        Payment.of(Payment.Kind.CHARGE, usd("110.00"), "pi_1", Payment.Scope.SINGLE_BOOKING, null),
                        Payment.of(Payment.Kind.REFUND, usd("10.00"), "re_1", Payment.Scope.SINGLE_BOOKING, null)))
                .trip(trip)
                .build();
    }

    /** A live booking with exactly one CHARGE row — the shape every real booking has before anything happens. */
    private static ExcursionBooking chargedExcursion(Trip trip, String charge) {
        return ExcursionBooking.builder()
                .id(UUID.randomUUID())
                .reference(BookingReference.of("BKG-CHGTST"))
                .ownerId(OWNER)
                .agreementStatus(AgreementStatus.LIVE)
                .createdAt(BOOKED_AT)
                .payments(List.of(
                        Payment.of(Payment.Kind.CHARGE, usd(charge), "pi_1", Payment.Scope.SINGLE_BOOKING, null)))
                .trip(trip)
                .build();
    }

    /** The same booking after the agreement ended — the shape a real cancelled booking has in the store. */
    private static ExcursionBooking cancelledExcursion(Trip trip, String charge) {
        return ExcursionBooking.builder()
                .id(UUID.randomUUID())
                .reference(BookingReference.of("BKG-CNCTST"))
                .ownerId(OWNER)
                .agreementStatus(AgreementStatus.CANCELLED)
                .createdAt(BOOKED_AT)
                .payments(List.of(
                        Payment.of(Payment.Kind.CHARGE, usd(charge), "pi_1", Payment.Scope.SINGLE_BOOKING, null)))
                .trip(trip)
                .build();
    }

    /** The trip of BKG-CGBK6P after a 50% cancellation, exactly as {@code Trip.cancelWholeTrip} leaves it. */
    private static Trip cancelledTrip(Cancellation record, String keptSales) {
        return Trip.builder()
                .id(UUID.randomUUID())
                .excursionRef(ExcursionRef.of(UUID.randomUUID(), "turkish-bath", UUID.randomUUID()))
                .customerState(CustomerState.of(CustomerState.Status.CANCELLED, BOOKED_AT, null, null))
                .schedule(Schedule.of(DEPARTURE.toLocalDate(), "09:00", DEPARTURE, "Africa/Cairo"))
                .party(Party.of(1, List.of()))
                .cancellationPolicy(policy())
                .totalSales(usdSales(keptSales))
                .excursionSnapshot(snapshot())
                .cancellation(record)
                .build();
    }

    // ── the excursion kind ───────────────────────────────────────────────────────────────────

    @Test
    void excursionViewCarriesTheWholeCustomerContract() {
        BookingView view = mapper.toView(excursionBooking(confirmedTrip()));

        assertThat(view).isInstanceOf(BookingView.ExcursionBookingView.class);
        BookingView.ExcursionBookingView excursion = (BookingView.ExcursionBookingView) view;

        assertThat(excursion.reference()).isEqualTo("BKG-EXCTST");
        assertThat(excursion.status()).isEqualTo(BookingView.Status.CONFIRMED);
        assertThat(excursion.bookedAt()).isEqualTo(BOOKED_AT);
        assertThat(excursion.date()).isEqualTo(DEPARTURE.toLocalDate());
        assertThat(excursion.timeSlot()).isEqualTo("09:00");
        assertThat(excursion.departureAt()).isEqualTo(DEPARTURE);
        assertThat(excursion.party().adults()).isEqualTo(2);
        assertThat(excursion.party().childAges()).containsExactly(6);

        // The excursion as sold, from the frozen snapshot.
        assertThat(excursion.excursion().slug()).isEqualTo("sunset-cruise");
        assertThat(excursion.excursion().title()).isEqualTo(t("Sunset Cruise"));
        assertThat(excursion.excursion().kind()).isEqualTo(BookingView.ExcursionKind.SHARED);
        assertThat(excursion.excursion().city()).isEqualTo(t("Hurghada"));
        assertThat(excursion.excursion().itinerary()).hasSize(1);
        // Where to actually go wins over what the snapshot froze.
        assertThat(excursion.excursion().meetingPoint().address()).isEqualTo("New Marina 1");

        // Money: the charge, and a processor refund row — money back on the card, already moved. (A
        // cancellation's store credit never writes a payment row; those refunds are read from the settlement.)
        assertThat(excursion.payment().paid().amount()).isEqualByComparingTo("110.00");
        assertThat(excursion.payment().paid().currency()).isEqualTo("USD");
        assertThat(excursion.payment().refunds()).hasSize(1);
        assertThat(excursion.payment().refunds().getFirst().status()).isEqualTo(BookingView.RefundStatus.PAID);
        assertThat(excursion.payment().refunds().getFirst().vehicle())
                .isEqualTo(BookingView.RefundVehicle.CARD);

        // The decided cancellation: allowed, best open tier 100%, ladder most generous first.
        assertThat(excursion.cancellation().allowed()).isTrue();
        assertThat(excursion.cancellation().freeCancellationUntil()).isEqualTo(DEPARTURE.minusHours(48));
        assertThat(excursion.cancellation().refundIfCancelledNow().percent()).isEqualTo(100);
        assertThat(excursion.cancellation().refundIfCancelledNow().amount().amount())
                .isEqualByComparingTo("100.00");
        assertThat(excursion.cancellation().terms()).extracting(BookingView.RefundTierView::refundPercent)
                .containsExactly(100, 50);
        assertThat(excursion.cancelled()).isNull();

        // The pickup: standing, time still owed, separately cancellable with its own money.
        assertThat(excursion.pickup().status()).isEqualTo(BookingView.PickupStatus.INCLUDED);
        assertThat(excursion.pickup().location()).isEqualTo(t("Hilton Plaza"));
        assertThat(excursion.pickup().locationType()).isEqualTo(BookingView.PlaceKind.HOTEL);
        assertThat(excursion.pickup().timeAnnounced()).isFalse();
        assertThat(excursion.pickup().cancellation().allowed()).isTrue();
        assertThat(excursion.pickup().cancellation().refundIfCancelledNow().amount().amount())
                .isEqualByComparingTo("10.00");

        // The sales price line by line — OFFER negative, the pickup its own line.
        assertThat(excursion.priceLines()).extracting(BookingView.PriceLineView::kind)
                .containsExactly(BookingView.LineKind.ADULT, BookingView.LineKind.CHILD,
                        BookingView.LineKind.OFFER, BookingView.LineKind.PICKUP);
        assertThat(excursion.priceLines().get(2).amount().amount()).isEqualByComparingTo("-5.00");

        // The whole question set, and the window still open (departure − 24h is ahead of the clock).
        assertThat(excursion.details().fields()).hasSize(1);
        BookingView.FieldView field = excursion.details().fields().getFirst();
        assertThat(field.code()).isEqualTo("full_name");
        assertThat(field.type()).isEqualTo(BookingView.AnswerType.TEXT);
        assertThat(field.scope()).isEqualTo(BookingView.AnswerScope.PER_TRAVELLER);
        assertThat(field.answers()).containsExactly(new BookingView.AnswerView(0, "Max Mustermann"));
        assertThat(excursion.details().amendment().allowed()).isTrue();
        assertThat(excursion.details().amendment().until()).isEqualTo(DEPARTURE.minusHours(24));

    }

    /**
     * The production shape that exposed this: a booking charged in USD whose supplier prices in EGP. The trip
     * breakdown is denominated in the SUPPLIER's currency (MarkedUpPrice keeps the cost currency through
     * `sales = cost + markup`), so its pax lines read "EGP 1,275.00" on a USD 29.16 booking — the supplier's
     * cost basis, shown to the customer as if it were the price they paid.
     */
    @Test
    void aLineInTheSuppliersCurrencyNeverReachesTheCustomer() {
        Trip trip = Trip.builder()
                .id(UUID.randomUUID())
                .excursionRef(ExcursionRef.of(UUID.randomUUID(), "sunset-cruise", UUID.randomUUID()))
                .customerState(CustomerState.of(CustomerState.Status.CONFIRMED, BOOKED_AT, null, null))
                .schedule(Schedule.of(DEPARTURE.toLocalDate(), "09:00", DEPARTURE, "Africa/Cairo"))
                .party(Party.of(1, List.of()))
                .cancellationPolicy(policy())
                // Charged in USD …
                .totalSales(Sales.of(Currency.USD, new BigDecimal("29.16"), null))
                .tripSales(Sales.of(Currency.USD, new BigDecimal("27.54"), null))
                // … but the breakdown carries the supplier's EGP figures.
                .tripBreakdown(TripBreakdown.of(
                        List.of(TripBreakdown.PaxLine.of(TripBreakdown.PaxType.ADULT, null,
                                MarkedUpPrice.of(null, null, null,
                                        Money.of(new BigDecimal("1275.00"), Currency.EGP)))),
                        MarkedUpPrice.of(null, null, null, Money.of(new BigDecimal("50.00"), Currency.EGP)),
                        Money.of(new BigDecimal("1275.00"), Currency.EGP)))
                .bookingFields(fields())
                .excursionSnapshot(snapshot())
                .pickup(Pickup.builder()
                        .location(Place.of(UUID.randomUUID(), t("Hilton Plaza"), LocationType.HOTEL,
                                UUID.randomUUID()))
                        .pickupTimeState(PickupTime.pending(BOOKED_AT))
                        .sales(Sales.of(Currency.USD, new BigDecimal("1.62"), null))
                        .build())
                .build();

        BookingView.ExcursionBookingView view =
                (BookingView.ExcursionBookingView) mapper.toView(excursionBooking(trip));

        assertThat(view.priceLines())
                .as("no line may be denominated in anything but the currency the customer was charged")
                .allSatisfy(line -> assertThat(line.amount().currency()).isEqualTo(Currency.USD.name()));
        assertThat(view.priceLines()).extracting(BookingView.PriceLineView::kind)
                .as("the adult line survives — restated, not dropped — and the pickup keeps its own Sales")
                .containsExactly(BookingView.LineKind.ADULT, BookingView.LineKind.PICKUP);
        // tripSales apportioned across the single pax line: all of it, and nothing invented.
        assertThat(view.priceLines().getFirst().amount().amount()).isEqualByComparingTo("27.54");
        assertThat(view.priceLines().get(1).amount().amount()).isEqualByComparingTo("1.62");
    }

    /**
     * The apportionment must not lose or invent a cent. Three EGP lines in an awkward ratio against a USD total
     * that does not divide evenly: rounding each line on its own would drift from the charged figure, which on a
     * receipt is the difference between arithmetic and a discrepancy.
     */
    @Test
    void restatedLinesAddUpToExactlyWhatWasCharged() {
        Trip trip = Trip.builder()
                .id(UUID.randomUUID())
                .excursionRef(ExcursionRef.of(UUID.randomUUID(), "sunset-cruise", UUID.randomUUID()))
                .customerState(CustomerState.of(CustomerState.Status.CONFIRMED, BOOKED_AT, null, null))
                .schedule(Schedule.of(DEPARTURE.toLocalDate(), "09:00", DEPARTURE, "Africa/Cairo"))
                .party(Party.of(2, List.of(6)))
                .cancellationPolicy(policy())
                .totalSales(Sales.of(Currency.USD, new BigDecimal("100.01"), null))
                .tripSales(Sales.of(Currency.USD, new BigDecimal("100.01"), null))
                .tripBreakdown(TripBreakdown.of(
                        List.of(TripBreakdown.PaxLine.of(TripBreakdown.PaxType.ADULT, null,
                                        MarkedUpPrice.of(null, null, null,
                                                Money.of(new BigDecimal("1000.00"), Currency.EGP))),
                                TripBreakdown.PaxLine.of(TripBreakdown.PaxType.ADULT, null,
                                        MarkedUpPrice.of(null, null, null,
                                                Money.of(new BigDecimal("1000.00"), Currency.EGP))),
                                TripBreakdown.PaxLine.of(TripBreakdown.PaxType.CHILD, 6,
                                        MarkedUpPrice.of(null, null, null,
                                                Money.of(new BigDecimal("1000.00"), Currency.EGP)))),
                        null,
                        Money.of(new BigDecimal("3000.00"), Currency.EGP)))
                .bookingFields(fields())
                .excursionSnapshot(snapshot())
                .build();

        BookingView.ExcursionBookingView view =
                (BookingView.ExcursionBookingView) mapper.toView(excursionBooking(trip));

        BigDecimal sum = view.priceLines().stream()
                .map(line -> line.amount().amount())
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        assertThat(sum)
                .as("three equal lines out of 100.01 must still total 100.01, not 100.00 or 100.02")
                .isEqualByComparingTo("100.01");
        assertThat(view.priceLines()).hasSize(3);
    }

    @Test
    void aNoShowReadsConfirmedAndOnlyTheActionsClose() {
        Trip trip = confirmedTrip();
        trip.apply(new com.example.demo.fulfilment.internal.domain.service.ServiceOperation.MarkNoShow(
                null, null, null, LocalDateTime.of(2026, 9, 9, 12, 0),
                Instant.parse("2026-09-09T10:00:00Z"), null, ActorRole.ADMIN));

        BookingView.ExcursionBookingView view =
                (BookingView.ExcursionBookingView) mapper.toView(excursionBooking(trip));

        // The customer is never told a no-show was recorded…
        assertThat(view.status()).isEqualTo(BookingView.Status.CONFIRMED);
        // …but nothing is cancellable or amendable any more: the trip is no longer internally confirmed.
        assertThat(view.cancellation().allowed()).isFalse();
        assertThat(view.details().amendment().allowed()).isFalse();
    }

    @Test
    void anOperatorCancellationCarriesTheReasonACustomerOneWithholdsIt() {
        Trip weatherCancelled = confirmedTrip();
        Cancellation byUs = Cancellation.of(Instant.parse("2026-08-05T08:00:00Z"), UUID.randomUUID(),
                ActorRole.ADMIN, CancellationReason.WEATHER, "storm", null, null, false, null, null, null, null);
        Trip trip = Trip.builder()
                .id(UUID.randomUUID())
                .customerState(CustomerState.of(CustomerState.Status.CANCELLED, BOOKED_AT, null, null))
                .schedule(Schedule.of(DEPARTURE.toLocalDate(), "09:00", DEPARTURE, "Africa/Cairo"))
                .party(weatherCancelled.party())
                .excursionSnapshot(snapshot())
                .cancellation(byUs)
                .build();
        ExcursionBooking booking = ExcursionBooking.builder()
                .id(UUID.randomUUID())
                .reference(BookingReference.of("BKG-CNCTST"))
                .ownerId(OWNER)
                .agreementStatus(AgreementStatus.CANCELLED)
                .createdAt(BOOKED_AT)
                .payments(List.of())
                .trip(trip)
                .build();

        BookingView.ExcursionBookingView view = (BookingView.ExcursionBookingView) mapper.toView(booking);
        assertThat(view.status()).isEqualTo(BookingView.Status.CANCELLED);
        assertThat(view.cancellation().allowed()).isFalse();
        assertThat(view.cancelled().reason()).isEqualTo(BookingView.CancellationReason.WEATHER);
        assertThat(view.cancelled().at()).isEqualTo(Instant.parse("2026-08-05T08:00:00Z"));

        // The same record cancelled by the customer themselves: the date travels, the reason does not.
        Cancellation byThem = Cancellation.of(Instant.parse("2026-08-05T08:00:00Z"), OWNER,
                ActorRole.CUSTOMER, CancellationReason.CUSTOMER_REQUEST, null, null, null, false,
                null, null, null, null);
        Trip theirTrip = Trip.builder()
                .id(UUID.randomUUID())
                .customerState(CustomerState.of(CustomerState.Status.CANCELLED, BOOKED_AT, null, null))
                .excursionSnapshot(snapshot())
                .party(Party.of(1, List.of()))
                .cancellation(byThem)
                .build();
        ExcursionBooking theirBooking = ExcursionBooking.builder()
                .id(UUID.randomUUID())
                .reference(BookingReference.of("BKG-CNCTS2"))
                .ownerId(OWNER)
                .agreementStatus(AgreementStatus.CANCELLED)
                .createdAt(BOOKED_AT)
                .payments(List.of())
                .trip(theirTrip)
                .build();

        BookingView.ExcursionBookingView theirView =
                (BookingView.ExcursionBookingView) mapper.toView(theirBooking);
        assertThat(theirView.cancelled().reason()).isNull();
        assertThat(theirView.cancelled().at()).isEqualTo(Instant.parse("2026-08-05T08:00:00Z"));
    }

    /**
     * The production shape that exposed this: BKG-CGBK6P, charged USD 29.16, cancelled by the customer inside
     * the 50% rung. The page said "no refund was due" and showed the full 29.16 — because refunds were read
     * from payment rows that a store-credit refund never writes. The settlement lives on the frozen record.
     */
    @Test
    void aCancelledExcursionShowsWhatCameBackAndTheTermsThatDecidedIt() {
        Trip trip = cancelledTrip(settled(ActorRole.CUSTOMER, CancellationReason.CUSTOMER_REQUEST, FIFTY,
                "14.58", "14.58"), "14.58");
        ExcursionBooking booking = cancelledExcursion(trip, "29.16");

        BookingView.ExcursionBookingView view = (BookingView.ExcursionBookingView) mapper.toView(booking);

        // What was charged stays the charge; what came back is its own figure.
        assertThat(view.payment().paid().amount()).isEqualByComparingTo("29.16");
        assertThat(view.payment().refunds()).hasSize(1);
        BookingView.RefundView refund = view.payment().refunds().getFirst();
        assertThat(refund.amount().amount()).isEqualByComparingTo("14.58");
        assertThat(refund.amount().currency()).isEqualTo("USD");
        assertThat(refund.status()).isEqualTo(BookingView.RefundStatus.PAID);
        assertThat(refund.vehicle()).isEqualTo(BookingView.RefundVehicle.STORE_CREDIT);

        // The record: when (the reason is theirs and withheld) and how the money settled.
        assertThat(view.cancelled().at()).isEqualTo(Instant.parse("2026-08-05T08:00:00Z"));
        assertThat(view.cancelled().reason()).isNull();
        BookingView.SettlementView settlement = view.cancelled().settlement();
        assertThat(settlement.basis().amount()).isEqualByComparingTo("29.16");
        assertThat(settlement.fee().amount()).isEqualByComparingTo("14.58");
        assertThat(settlement.refunded().amount()).isEqualByComparingTo("14.58");
        assertThat(settlement.refundPercent()).isEqualTo(50);
        assertThat(settlement.vehicle()).isEqualTo(BookingView.RefundVehicle.STORE_CREDIT);

        // The card says the same: paid, and what came back.
        BookingSummaryView.ExcursionBookingSummaryView card =
                (BookingSummaryView.ExcursionBookingSummaryView) mapper.toSummary(booking);
        assertThat(card.paid().amount()).isEqualByComparingTo("29.16");
        assertThat(card.refunded().amount()).isEqualByComparingTo("14.58");
        assertThat(card.cancelled().settlement().fee().amount()).isEqualByComparingTo("14.58");
    }

    /** No tier still open: the fee is everything they paid, and the record says so in figures, not silence. */
    @Test
    void aNoRefundCancellationSaysSoInFigures() {
        Trip trip = cancelledTrip(settled(ActorRole.CUSTOMER, CancellationReason.CUSTOMER_REQUEST, null,
                "29.16", "0.00"), "29.16");
        ExcursionBooking booking = cancelledExcursion(trip, "29.16");

        BookingView.ExcursionBookingView view = (BookingView.ExcursionBookingView) mapper.toView(booking);

        assertThat(view.payment().refunds()).isEmpty();
        BookingView.SettlementView settlement = view.cancelled().settlement();
        assertThat(settlement.basis().amount()).isEqualByComparingTo("29.16");
        assertThat(settlement.fee().amount()).isEqualByComparingTo("29.16");
        assertThat(settlement.refunded().amount()).isEqualByComparingTo("0.00");
        assertThat(settlement.refundPercent()).isNull();
        assertThat(settlement.vehicle()).isNull();

        BookingSummaryView.ExcursionBookingSummaryView card =
                (BookingSummaryView.ExcursionBookingSummaryView) mapper.toSummary(booking);
        assertThat(card.refunded()).isNull();
    }

    /**
     * Driven through the domain: the customer drops the hotel pickup and keeps the trip. The pickup's own
     * record carries its refund; the booking stands, so there is no cancelled block — but the refund shows.
     */
    @Test
    void aPickupCancelledOnItsOwnRefundsWithoutEndingTheBooking() {
        Trip trip = Trip.builder()
                .id(UUID.randomUUID())
                .excursionRef(ExcursionRef.of(UUID.randomUUID(), "sunset-cruise", UUID.randomUUID()))
                .customerState(CustomerState.of(CustomerState.Status.CONFIRMED, BOOKED_AT, null, null))
                .schedule(Schedule.of(DEPARTURE.toLocalDate(), "09:00", DEPARTURE, "Africa/Cairo"))
                .party(Party.of(2, List.of()))
                .cancellationPolicy(policy())
                .totalSales(usdSales("110.00"))
                .totalCost(Cost.of(Currency.USD, new BigDecimal("50.00")))
                .excursionSnapshot(snapshot())
                .pickup(Pickup.builder()
                        .location(Place.of(UUID.randomUUID(), t("Hilton Plaza"), LocationType.HOTEL,
                                UUID.randomUUID()))
                        .pickupTimeState(PickupTime.pending(BOOKED_AT))
                        .sales(usdSales("10.00"))
                        .cost(Cost.of(Currency.USD, new BigDecimal("4.00")))
                        .build())
                .build();
        ExcursionBooking booking = chargedExcursion(trip, "110.00");

        booking.cancelPickup(INSIDE_FIFTY, customerRequest());

        BookingView.ExcursionBookingView view = (BookingView.ExcursionBookingView) mapper.toView(booking);
        assertThat(view.status()).isEqualTo(BookingView.Status.CONFIRMED);
        assertThat(view.cancelled()).isNull();
        assertThat(view.pickup().status()).isEqualTo(BookingView.PickupStatus.CANCELLED);
        assertThat(view.payment().refunds()).hasSize(1);
        assertThat(view.payment().refunds().getFirst().amount().amount()).isEqualByComparingTo("5.00");
        assertThat(view.payment().refunds().getFirst().vehicle()).isEqualTo(BookingView.RefundVehicle.STORE_CREDIT);
        BookingSummaryView.ExcursionBookingSummaryView card =
                (BookingSummaryView.ExcursionBookingSummaryView) mapper.toSummary(booking);
        assertThat(card.refunded().amount()).isEqualByComparingTo("5.00");
    }

    /**
     * Driven through the domain, with a pickup: cancelling the whole trip marks the pickup as cancelled with
     * it, but with no figures of its own — the trip's settlement already covers it. One refund, not two.
     */
    @Test
    void thePickupMarkedWithItsTripDoesNotCountTwice() {
        Trip trip = Trip.builder()
                .id(UUID.randomUUID())
                .excursionRef(ExcursionRef.of(UUID.randomUUID(), "turkish-bath", UUID.randomUUID()))
                .customerState(CustomerState.of(CustomerState.Status.CONFIRMED, BOOKED_AT, null, null))
                .schedule(Schedule.of(DEPARTURE.toLocalDate(), "09:00", DEPARTURE, "Africa/Cairo"))
                .party(Party.of(1, List.of()))
                .cancellationPolicy(policy())
                .totalSales(usdSales("29.16"))
                .excursionSnapshot(snapshot())
                .pickup(Pickup.builder()
                        .location(Place.of(UUID.randomUUID(), t("Hilton Plaza"), LocationType.HOTEL,
                                UUID.randomUUID()))
                        .pickupTimeState(PickupTime.pending(BOOKED_AT))
                        .sales(usdSales("1.62"))
                        .build())
                .build();
        ExcursionBooking booking = chargedExcursion(trip, "29.16");

        booking.cancel(INSIDE_FIFTY, customerRequest());

        BookingView.ExcursionBookingView view = (BookingView.ExcursionBookingView) mapper.toView(booking);
        assertThat(view.status()).isEqualTo(BookingView.Status.CANCELLED);
        assertThat(view.pickup().status()).isEqualTo(BookingView.PickupStatus.CANCELLED);
        assertThat(view.payment().refunds()).hasSize(1);
        assertThat(view.payment().refunds().getFirst().amount().amount()).isEqualByComparingTo("14.58");
        BookingView.SettlementView settlement = view.cancelled().settlement();
        assertThat(settlement.basis().amount()).isEqualByComparingTo("29.16");
        assertThat(settlement.fee().amount()).isEqualByComparingTo("14.58");
        assertThat(settlement.refunded().amount()).isEqualByComparingTo("14.58");
        assertThat(settlement.refundPercent()).isEqualTo(50);
        BookingSummaryView.ExcursionBookingSummaryView card =
                (BookingSummaryView.ExcursionBookingSummaryView) mapper.toSummary(booking);
        assertThat(card.refunded().amount()).isEqualByComparingTo("14.58");
    }

    @Test
    void excursionSummaryLeadsWithTheStandingPickupAndTheMoneyBothWays() {
        BookingSummaryView summary = mapper.toSummary(excursionBooking(confirmedTrip()));

        assertThat(summary).isInstanceOf(BookingSummaryView.ExcursionBookingSummaryView.class);
        BookingSummaryView.ExcursionBookingSummaryView card =
                (BookingSummaryView.ExcursionBookingSummaryView) summary;
        assertThat(card.reference()).isEqualTo("BKG-EXCTST");
        assertThat(card.title()).isEqualTo(t("Sunset Cruise"));
        assertThat(card.date()).isEqualTo(DEPARTURE.toLocalDate());
        assertThat(card.pickupIncluded()).isTrue();
        assertThat(card.pickup().location()).isEqualTo(t("Hilton Plaza"));
        assertThat(card.pickup().timeAnnounced()).isFalse();
        // A standing pickup means no meeting point on the card — directions they don't need.
        assertThat(card.meetingPoint()).isNull();
        assertThat(card.paid().amount()).isEqualByComparingTo("110.00");
        // paid stays the original charge; refunded says what came back — the pair expresses a partial refund.
        assertThat(card.refunded().amount()).isEqualByComparingTo("10.00");
    }

    // ── the transfer kind ────────────────────────────────────────────────────────────────────

    private static Ride outbound() {
        return Ride.builder()
                .id(UUID.randomUUID())
                .direction(Ride.Direction.OUTBOUND)
                .customerState(CustomerState.of(CustomerState.Status.CONFIRMED, BOOKED_AT, null, null))
                .date(LocalDate.of(2026, 9, 10))
                .pickupTime(LocalTime.of(9, 30))
                .pickupTimeState(PickupTime.scheduled(BOOKED_AT))
                .from(Place.of(UUID.randomUUID(), t("Hurghada Airport"), LocationType.AIRPORT, UUID.randomUUID()))
                .to(Place.of(UUID.randomUUID(), t("Hilton Plaza"), LocationType.HOTEL, UUID.randomUUID()))
                .flightDetails(new FlightDetails.Arrival("XQ123", "FRA", LocalDateTime.of(2026, 9, 10, 9, 0)))
                .roomNumber("214")
                .vehicle(Vehicle.of("Minivan", "Toyota", "Hiace", 8, null,
                        Vehicle.Features.of(true, false, true, false)))
                .party(Party.of(2, List.of()))
                .cancellationPolicy(policy())
                .bookingFields(fields())
                .sales(Sales.of(Currency.USD, new BigDecimal("25.00"), null))
                .build();
    }

    private static Ride cancelledReturn() {
        return Ride.builder()
                .id(UUID.randomUUID())
                .direction(Ride.Direction.RETURN)
                .customerState(CustomerState.of(CustomerState.Status.CANCELLED, BOOKED_AT, null, null))
                .date(LocalDate.of(2026, 9, 17))
                .from(Place.of(UUID.randomUUID(), t("Hilton Plaza"), LocationType.HOTEL, UUID.randomUUID()))
                .to(Place.of(UUID.randomUUID(), t("Hurghada Airport"), LocationType.AIRPORT, UUID.randomUUID()))
                .party(Party.of(2, List.of()))
                .cancellation(Cancellation.of(Instant.parse("2026-08-06T08:00:00Z"), OWNER,
                        ActorRole.CUSTOMER, CancellationReason.CUSTOMER_REQUEST, null, null, null, false,
                        null, null, null, null))
                .sales(Sales.of(Currency.USD, new BigDecimal("0.00"), null))
                .build();
    }

    /** A return leg the customer cancelled inside the 50% rung — USD 25.00 sold, 12.50 kept, 12.50 back. */
    private static Ride refundedReturn() {
        return Ride.builder()
                .id(UUID.randomUUID())
                .direction(Ride.Direction.RETURN)
                .customerState(CustomerState.of(CustomerState.Status.CANCELLED, BOOKED_AT, null, null))
                .date(LocalDate.of(2026, 9, 17))
                .from(Place.of(UUID.randomUUID(), t("Hilton Plaza"), LocationType.HOTEL, UUID.randomUUID()))
                .to(Place.of(UUID.randomUUID(), t("Hurghada Airport"), LocationType.AIRPORT, UUID.randomUUID()))
                .party(Party.of(2, List.of()))
                .cancellationPolicy(policy())
                .cancellation(settled(ActorRole.CUSTOMER, CancellationReason.CUSTOMER_REQUEST, FIFTY,
                        "12.50", "12.50"))
                .sales(usdSales("12.50"))
                .build();
    }

    private static TransferBooking transferBooking(Ride... rides) {
        return TransferBooking.builder()
                .id(UUID.randomUUID())
                .reference(BookingReference.of("BKG-TRFTST"))
                .ownerId(OWNER)
                .agreementStatus(AgreementStatus.LIVE)
                .createdAt(BOOKED_AT)
                .payments(List.of(
                        Payment.of(Payment.Kind.CHARGE, usd("40.00"), "pi_2", Payment.Scope.SINGLE_BOOKING, null)))
                .rides(Rides.of(List.of(rides)))
                .build();
    }

    @Test
    void transferViewKeepsEveryRideItsOwnLittleWorld() {
        BookingView view = mapper.toView(transferBooking(outbound(), cancelledReturn()));

        assertThat(view).isInstanceOf(BookingView.TransferBookingView.class);
        BookingView.TransferBookingView transfer = (BookingView.TransferBookingView) view;

        assertThat(transfer.kind()).isEqualTo(BookingView.TransferKind.ROUND_TRIP);
        // A cancelled return with a standing outbound reads CONFIRMED at the booking level.
        assertThat(transfer.status()).isEqualTo(BookingView.Status.CONFIRMED);
        assertThat(transfer.cancelled()).isNull(); // the agreement stands; the record belongs to the ride
        assertThat(transfer.party().adults()).isEqualTo(2);
        assertThat(transfer.rides()).hasSize(2);

        BookingView.RideView out = transfer.rides().getFirst();
        assertThat(out.status()).isEqualTo(BookingView.Status.CONFIRMED);
        assertThat(out.direction()).isEqualTo(BookingView.RideDirection.OUTBOUND);
        assertThat(out.from().type()).isEqualTo(BookingView.PlaceKind.AIRPORT);
        assertThat(out.flight().kind()).isEqualTo(BookingView.FlightKind.ARRIVAL);
        assertThat(out.flight().departureAirport()).isEqualTo("FRA");
        assertThat(out.flight().destinationAirport()).isNull(); // only the shape's own half is filled
        assertThat(out.roomNumber()).isEqualTo("214");
        assertThat(out.vehicle().category()).isEqualTo("Minivan");
        assertThat(out.cancellation().allowed()).isTrue();
        assertThat(out.details().amendment().allowed()).isTrue();

        BookingView.RideView back = transfer.rides().get(1);
        assertThat(back.status()).isEqualTo(BookingView.Status.CANCELLED);
        assertThat(back.cancellation().allowed()).isFalse();

        // Cancelling everything at once, with ONE ride standing: the booking-level option IS that ride's
        // own — full ladder, real percent — so the page reads like an excursion's instead of the stripped
        // aggregate built for the several-rides case.
        assertThat(transfer.cancellation().allowed()).isTrue();
        assertThat(transfer.cancellation().refundIfCancelledNow().amount().amount())
                .isEqualByComparingTo("25.00");
        assertThat(transfer.cancellation().refundIfCancelledNow().percent()).isEqualTo(100);
        assertThat(transfer.cancellation().terms()).extracting(BookingView.RefundTierView::refundPercent)
                .containsExactly(100, 50);
    }

    /** One leg called off, the other still to run: the refund shows, but the booking is not "cancelled". */
    @Test
    void aCancelledRideRefundsWhileTheBookingStands() {
        BookingView.TransferBookingView view =
                (BookingView.TransferBookingView) mapper.toView(transferBooking(outbound(), refundedReturn()));

        assertThat(view.status()).isEqualTo(BookingView.Status.CONFIRMED);
        assertThat(view.cancelled()).isNull();
        assertThat(view.payment().refunds()).hasSize(1);
        assertThat(view.payment().refunds().getFirst().amount().amount()).isEqualByComparingTo("12.50");
        assertThat(view.payment().refunds().getFirst().vehicle()).isEqualTo(BookingView.RefundVehicle.STORE_CREDIT);
    }

    /** The agreement ended: the outbound ran, the return was cancelled — its record is the booking's settlement. */
    @Test
    void aCancelledTransferCarriesItsRidesSettlement() {
        Ride ran = Ride.builder()
                .id(UUID.randomUUID())
                .direction(Ride.Direction.OUTBOUND)
                .customerState(CustomerState.of(CustomerState.Status.COMPLETED, BOOKED_AT, null, null))
                .date(LocalDate.of(2026, 9, 10))
                .from(Place.of(UUID.randomUUID(), t("Hurghada Airport"), LocationType.AIRPORT, UUID.randomUUID()))
                .to(Place.of(UUID.randomUUID(), t("Hilton Plaza"), LocationType.HOTEL, UUID.randomUUID()))
                .party(Party.of(2, List.of()))
                .cancellationPolicy(policy())
                .sales(usdSales("25.00"))
                .build();
        TransferBooking booking = TransferBooking.builder()
                .id(UUID.randomUUID())
                .reference(BookingReference.of("BKG-TRFCNC"))
                .ownerId(OWNER)
                .agreementStatus(AgreementStatus.CANCELLED)
                .createdAt(BOOKED_AT)
                .payments(List.of(
                        Payment.of(Payment.Kind.CHARGE, usd("50.00"), "pi_3", Payment.Scope.SINGLE_BOOKING, null)))
                .rides(Rides.of(List.of(ran, refundedReturn())))
                .build();

        BookingView.TransferBookingView view = (BookingView.TransferBookingView) mapper.toView(booking);

        assertThat(view.payment().refunds()).hasSize(1);
        BookingView.SettlementView settlement = view.cancelled().settlement();
        assertThat(settlement.basis().amount()).isEqualByComparingTo("25.00");
        assertThat(settlement.fee().amount()).isEqualByComparingTo("12.50");
        assertThat(settlement.refunded().amount()).isEqualByComparingTo("12.50");
        assertThat(settlement.refundPercent()).isEqualTo(50);
        assertThat(settlement.vehicle()).isEqualTo(BookingView.RefundVehicle.STORE_CREDIT);
        assertThat(view.cancelled().reason()).isNull(); // the customer's own doing
    }

    @Test
    void transferSummaryPutsEachRidesRouteOnOneLine() {
        BookingSummaryView summary = mapper.toSummary(transferBooking(outbound(), cancelledReturn()));

        assertThat(summary).isInstanceOf(BookingSummaryView.TransferBookingSummaryView.class);
        BookingSummaryView.TransferBookingSummaryView card =
                (BookingSummaryView.TransferBookingSummaryView) summary;
        assertThat(card.kind()).isEqualTo(BookingView.TransferKind.ROUND_TRIP);
        assertThat(card.paid().amount()).isEqualByComparingTo("40.00");
        assertThat(card.rides()).hasSize(2);
        assertThat(card.rides().getFirst().from()).isEqualTo(t("Hurghada Airport"));
        assertThat(card.rides().getFirst().vehicleCategory()).isEqualTo("Minivan");
        assertThat(card.rides().get(1).status()).isEqualTo(BookingView.Status.CANCELLED);
        // Positional legIndex — the key transfer-leg reviews are matched on.
        assertThat(card.rides().getFirst().legIndex()).isZero();
        assertThat(card.rides().get(1).legIndex()).isEqualTo(1);
    }

    // ── the reader's owner scope ─────────────────────────────────────────────────────────────

    @Test
    void aForeignBookingReadsExactlyLikeAMissingOne() {
        BookingRepository repository = mock(BookingRepository.class);
        CustomerBookingReader reader = new CustomerBookingReader(repository, mapper);
        Booking booking = excursionBooking(confirmedTrip());
        when(repository.findByReference("BKG-EXCTST")).thenReturn(Optional.of(booking));

        assertThat(reader.find("BKG-EXCTST", OWNER)).isPresent();
        assertThat(reader.find("BKG-EXCTST", UUID.randomUUID())).isEmpty();
    }
}
