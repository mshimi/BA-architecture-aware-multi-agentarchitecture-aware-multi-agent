package com.example.demo.fulfilment.internal.queries.review;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.example.demo.fulfilment.BookingReviewFacts;
import com.example.demo.fulfilment.internal.domain.agreement.AgreementStatus;
import com.example.demo.fulfilment.internal.domain.agreement.BookingReference;
import com.example.demo.fulfilment.internal.domain.agreement.BookingRepository;
import com.example.demo.fulfilment.internal.domain.excursion.ExcursionBooking;
import com.example.demo.fulfilment.internal.domain.excursion.ExcursionRef;
import com.example.demo.fulfilment.internal.domain.excursion.Trip;
import com.example.demo.fulfilment.internal.domain.lifecycle.CustomerState;
import com.example.demo.fulfilment.internal.domain.service.Place;
import com.example.demo.fulfilment.internal.domain.service.LocationType;
import com.example.demo.fulfilment.internal.domain.transfer.Ride;
import com.example.demo.fulfilment.internal.domain.transfer.Rides;
import com.example.demo.fulfilment.internal.domain.transfer.RouteRef;
import com.example.demo.fulfilment.internal.domain.transfer.TransferBooking;
import com.example.demo.language.Language;
import com.example.demo.shared.domain.i18n.Translated;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * The review facts port over the aggregate: an owned, completed excursion booking answers with its frozen
 * subject; everything else — foreign, unknown, the other kind — answers empty, indistinguishably. A
 * confirmed trip answers {@code completed=false} (the review side refuses it), and a null supplier passes
 * through as null (the review side refuses that too — the port reports, it does not judge). The transfer
 * side answers per leg: every ride the booking has held, {@code legIndex} = position in the append-only
 * list, place types mapped by name onto the public geography enum.
 */
class BookingReviewFactsReaderTest {

    private static final UUID OWNER = UUID.randomUUID();
    private static final UUID EXCURSION = UUID.randomUUID();
    private static final UUID SUPPLIER = UUID.randomUUID();

    private final BookingRepository bookings = mock(BookingRepository.class);
    private final BookingReviewFactsReader reader = new BookingReviewFactsReader(bookings);

    private static Trip trip(CustomerState.Status status, UUID supplierId) {
        return Trip.builder()
                .id(UUID.randomUUID())
                .excursionRef(ExcursionRef.of(EXCURSION, "sunset-cruise", supplierId))
                .customerState(CustomerState.of(status, Instant.parse("2026-08-01T09:00:00Z"), null, null))
                .build();
    }

    private static ExcursionBooking booking(Trip trip) {
        return ExcursionBooking.builder()
                .id(UUID.randomUUID())
                .reference(BookingReference.of("BKG-FACTS"))
                .ownerId(OWNER)
                .agreementStatus(AgreementStatus.LIVE)
                .createdAt(Instant.parse("2026-08-01T09:00:00Z"))
                .payments(List.of())
                .trip(trip)
                .build();
    }

    @Test
    void anOwnedCompletedExcursionAnswersWithItsFrozenSubject() {
        when(bookings.findByReference("BKG-FACTS"))
                .thenReturn(Optional.of(booking(trip(CustomerState.Status.COMPLETED, SUPPLIER))));

        BookingReviewFacts.ExcursionSubject subject = reader.excursionSubject("BKG-FACTS", OWNER).orElseThrow();

        assertThat(subject.completed()).isTrue();
        assertThat(subject.excursionId()).isEqualTo(EXCURSION);
        assertThat(subject.excursionSlug()).isEqualTo("sunset-cruise");
        assertThat(subject.supplierId()).isEqualTo(SUPPLIER);
    }

    @Test
    void aConfirmedTripAnswersNotCompleted() {
        when(bookings.findByReference("BKG-FACTS"))
                .thenReturn(Optional.of(booking(trip(CustomerState.Status.CONFIRMED, SUPPLIER))));

        assertThat(reader.excursionSubject("BKG-FACTS", OWNER).orElseThrow().completed()).isFalse();
    }

    @Test
    void aMissingSupplierPassesThroughAsNull() {
        when(bookings.findByReference("BKG-FACTS"))
                .thenReturn(Optional.of(booking(trip(CustomerState.Status.COMPLETED, null))));

        assertThat(reader.excursionSubject("BKG-FACTS", OWNER).orElseThrow().supplierId()).isNull();
    }

    @Test
    void foreignAndUnknownAnswerExactlyAlike() {
        when(bookings.findByReference("BKG-FACTS"))
                .thenReturn(Optional.of(booking(trip(CustomerState.Status.COMPLETED, SUPPLIER))));
        when(bookings.findByReference("BKG-GONE")).thenReturn(Optional.empty());

        assertThat(reader.excursionSubject("BKG-FACTS", UUID.randomUUID())).isEmpty();
        assertThat(reader.excursionSubject("BKG-GONE", OWNER)).isEmpty();
    }

    @Test
    void aTransferBookingAnswersEmpty() {
        when(bookings.findByReference("BKG-FACTS")).thenReturn(Optional.of(transferBooking()));

        assertThat(reader.excursionSubject("BKG-FACTS", OWNER)).isEmpty();
    }

    // ── the transfer subject ─────────────────────────────────────────────────────────────────

    private static final UUID ROUTE_OUT = UUID.randomUUID();
    private static final UUID ROUTE_BACK = UUID.randomUUID();
    private static final UUID SUPPLIER_BACK = UUID.randomUUID();

    private static Translated<String> t(String value) {
        return new Translated<>(Map.of(Language.ENGLISH, value));
    }

    private static Ride ride(CustomerState.Status status, UUID routeId, UUID supplierId,
            LocationType from, LocationType to) {
        return Ride.builder()
                .id(UUID.randomUUID())
                .customerState(CustomerState.of(status, Instant.parse("2026-08-01T09:00:00Z"), null, null))
                .date(LocalDate.of(2026, 9, 10))
                .routeRef(RouteRef.of(routeId, supplierId))
                .from(from == null ? null : Place.of(UUID.randomUUID(), t("From"), from, null))
                .to(to == null ? null : Place.of(UUID.randomUUID(), t("To"), to, null))
                .build();
    }

    private static TransferBooking transferBooking(Ride... rides) {
        return TransferBooking.builder()
                .id(UUID.randomUUID())
                .reference(BookingReference.of("BKG-FACTS"))
                .ownerId(OWNER)
                .agreementStatus(AgreementStatus.LIVE)
                .createdAt(Instant.parse("2026-08-01T09:00:00Z"))
                .payments(List.of())
                .rides(Rides.of(List.of(rides)))
                .build();
    }

    @Test
    void everyLegAnswersInOrderWithItsOwnRouteSupplierAndPlaceTypes() {
        when(bookings.findByReference("BKG-FACTS")).thenReturn(Optional.of(transferBooking(
                ride(CustomerState.Status.COMPLETED, ROUTE_OUT, SUPPLIER, LocationType.AIRPORT, LocationType.HOTEL),
                ride(CustomerState.Status.CONFIRMED, ROUTE_BACK, SUPPLIER_BACK, LocationType.HOTEL,
                        LocationType.AIRPORT))));

        BookingReviewFacts.TransferSubject subject = reader.transferSubject("BKG-FACTS", OWNER).orElseThrow();

        assertThat(subject.legs()).hasSize(2);
        BookingReviewFacts.TransferLeg outbound = subject.legs().getFirst();
        assertThat(outbound.legIndex()).isZero();
        assertThat(outbound.completed()).isTrue();
        assertThat(outbound.tripId()).isEqualTo(ROUTE_OUT);
        assertThat(outbound.supplierId()).isEqualTo(SUPPLIER);
        assertThat(outbound.fromType()).isEqualTo(com.example.demo.geography.LocationType.AIRPORT);
        assertThat(outbound.toType()).isEqualTo(com.example.demo.geography.LocationType.HOTEL);
        assertThat(outbound.vehicleId()).isNull(); // the frozen vehicle snapshot carries no id yet
        BookingReviewFacts.TransferLeg back = subject.legs().get(1);
        assertThat(back.legIndex()).isEqualTo(1);
        assertThat(back.completed()).isFalse();
        assertThat(back.supplierId()).isEqualTo(SUPPLIER_BACK);
    }

    @Test
    void aLegWithoutCapturedPlacesAnswersNullTypes() {
        when(bookings.findByReference("BKG-FACTS")).thenReturn(Optional.of(transferBooking(
                ride(CustomerState.Status.COMPLETED, ROUTE_OUT, SUPPLIER, null, null))));

        BookingReviewFacts.TransferLeg leg = reader.transferSubject("BKG-FACTS", OWNER).orElseThrow()
                .legs().getFirst();

        assertThat(leg.fromType()).isNull();
        assertThat(leg.toType()).isNull();
    }

    @Test
    void transferForeignUnknownAndExcursionAnswerExactlyAlike() {
        when(bookings.findByReference("BKG-FACTS")).thenReturn(Optional.of(transferBooking(
                ride(CustomerState.Status.COMPLETED, ROUTE_OUT, SUPPLIER, null, null))));
        when(bookings.findByReference("BKG-GONE")).thenReturn(Optional.empty());
        when(bookings.findByReference("BKG-EXC"))
                .thenReturn(Optional.of(booking(trip(CustomerState.Status.COMPLETED, SUPPLIER))));

        assertThat(reader.transferSubject("BKG-FACTS", UUID.randomUUID())).isEmpty();
        assertThat(reader.transferSubject("BKG-GONE", OWNER)).isEmpty();
        assertThat(reader.transferSubject("BKG-EXC", OWNER)).isEmpty();
    }
}
