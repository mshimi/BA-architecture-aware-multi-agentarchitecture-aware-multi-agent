package com.example.demo.fulfilment.internal.domain.excursion;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.fulfilment.TripEvent;
import com.example.demo.fulfilment.internal.domain.agreement.AgreementStatus;
import com.example.demo.fulfilment.internal.domain.agreement.BookingReference;
import com.example.demo.fulfilment.internal.domain.cancellation.ActorRole;
import com.example.demo.fulfilment.internal.domain.lifecycle.CustomerState;
import com.example.demo.fulfilment.internal.domain.service.LocationType;
import com.example.demo.fulfilment.internal.domain.service.Place;
import com.example.demo.fulfilment.internal.domain.service.ServiceOperation;
import com.example.demo.language.Language;
import com.example.demo.shared.domain.i18n.Translated;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * What operating a booking ANNOUNCES — the queue {@code BookingRepository.save} drains. A completion queues
 * {@code TripEvent.TripCompleted} with the owner and reference the review invitation needs; asking twice
 * announces once, because the second apply is a no-op and announcing it would say something happened.
 */
class ExcursionBookingAnnouncementsTest {

    private static final UUID OWNER = UUID.randomUUID();
    private static final LocalDateTime DEPARTED = LocalDateTime.of(2026, 8, 9, 9, 0);
    private static final Instant AT = Instant.parse("2026-08-10T08:00:00Z");

    private static ExcursionBooking booking() {
        Trip trip = Trip.builder()
                .id(UUID.randomUUID())
                .excursionRef(ExcursionRef.of(UUID.randomUUID(), "sunset-cruise", UUID.randomUUID()))
                .customerState(CustomerState.of(CustomerState.Status.CONFIRMED,
                        Instant.parse("2026-08-01T09:00:00Z"), null, null))
                .schedule(Schedule.of(DEPARTED.toLocalDate(), "09:00", DEPARTED, "Africa/Cairo"))
                .build();
        return ExcursionBooking.builder()
                .id(UUID.randomUUID())
                .reference(BookingReference.of("BKG-ANNOUNCE"))
                .ownerId(OWNER)
                .agreementStatus(AgreementStatus.LIVE)
                .createdAt(Instant.parse("2026-08-01T09:00:00Z"))
                .payments(List.of())
                .trip(trip)
                .build();
    }

    /** The queued events, read the way Spring Data drains them. */
    @SuppressWarnings("unchecked")
    private static Collection<Object> queued(ExcursionBooking booking) {
        return (Collection<Object>) ReflectionTestUtils.invokeMethod(booking, "domainEvents");
    }

    private static ServiceOperation.Complete complete() {
        // The day after departure — the day-based gate is open.
        return new ServiceOperation.Complete("day board", LocalDate.of(2026, 8, 10).atStartOfDay(),
                AT, UUID.randomUUID(), ActorRole.ADMIN);
    }

    @Test
    void completingTheTripAnnouncesTripCompletedWithOwnerAndReference() {
        ExcursionBooking booking = booking();

        booking.operate(null, complete());

        assertThat(queued(booking)).singleElement().isInstanceOfSatisfying(TripEvent.TripCompleted.class, event -> {
            assertThat(event.reference()).isEqualTo("BKG-ANNOUNCE");
            assertThat(event.ownerId()).isEqualTo(OWNER);
            assertThat(event.at()).isEqualTo(AT);
        });
    }

    @Test
    void settingThePickupTimeAnnouncesThePickupDetailsAndStoresTheHour() {
        Trip trip = Trip.builder()
                .id(UUID.randomUUID())
                .excursionRef(ExcursionRef.of(UUID.randomUUID(), "sunset-cruise", UUID.randomUUID()))
                .customerState(CustomerState.of(CustomerState.Status.CONFIRMED,
                        Instant.parse("2026-08-01T09:00:00Z"), null, null))
                .schedule(Schedule.of(DEPARTED.toLocalDate(), "09:00", DEPARTED, "Africa/Cairo"))
                .pickup(Pickup.builder()
                        .location(Place.of(UUID.randomUUID(),
                                new Translated<>(Map.of(Language.ENGLISH, "Steigenberger Al Dau Beach Hotel")),
                                LocationType.HOTEL, UUID.randomUUID()))
                        .build())
                .build();
        ExcursionBooking booking = ExcursionBooking.builder()
                .id(UUID.randomUUID())
                .reference(BookingReference.of("BKG-ANNOUNCE"))
                .ownerId(OWNER)
                .agreementStatus(AgreementStatus.LIVE)
                .createdAt(Instant.parse("2026-08-01T09:00:00Z"))
                .payments(List.of())
                .trip(trip)
                .build();

        booking.operate(null, new ServiceOperation.SetPickupTime(LocalTime.of(7, 30), "supplier confirmed",
                AT, UUID.randomUUID(), ActorRole.ADMIN));

        // The hour actually lands on the pickup — the old signature moved only the state and dropped it.
        assertThat(trip.pickup().pickupTime()).isEqualTo(LocalTime.of(7, 30));
        assertThat(queued(booking)).singleElement()
                .isInstanceOfSatisfying(TripEvent.PickupTimeSet.class, event -> {
                    assertThat(event.reference()).isEqualTo("BKG-ANNOUNCE");
                    assertThat(event.ownerId()).isEqualTo(OWNER);
                    assertThat(event.pickupAt()).isEqualTo(LocalDateTime.of(DEPARTED.toLocalDate(), LocalTime.of(7, 30)));
                    assertThat(event.pickupPoint().raw())
                            .containsEntry(Language.ENGLISH, "Steigenberger Al Dau Beach Hotel");
                });
    }

    @Test
    void aRefusedSecondCompleteAnnouncesNothingNew() {
        ExcursionBooking booking = booking();
        booking.operate(null, complete());

        // An outcome is not revised by a later act — the second complete is refused, and the queue must not
        // have grown for a change that never happened.
        org.assertj.core.api.Assertions.assertThatExceptionOfType(
                        com.example.demo.fulfilment.TripException.OperationNotAllowed.class)
                .isThrownBy(() -> booking.operate(null, complete()));
        assertThat(queued(booking)).hasSize(1);
    }

    @Test
    void changingTheMeetingPointAnnouncesWhereToGoNow() {
        ExcursionBooking booking = booking(); // the fixture trip has no pickup, so the change is allowed

        booking.changeMeetingPoint(MeetingPoint.of(
                new Translated<>(Map.of(Language.ENGLISH, "Marina gate 4")), "El Corniche 12"));

        assertThat(queued(booking)).singleElement()
                .isInstanceOfSatisfying(TripEvent.MeetingPointChanged.class, event -> {
                    assertThat(event.reference()).isEqualTo("BKG-ANNOUNCE");
                    assertThat(event.ownerId()).isEqualTo(OWNER);
                    assertThat(event.meetingPoint().raw()).containsEntry(Language.ENGLISH, "Marina gate 4");
                    assertThat(event.address()).isEqualTo("El Corniche 12");
                });
    }

    @Test
    void movingTheSupplierAnnouncesTheNewState() {
        UUID supplierId = UUID.randomUUID();
        Trip trip = Trip.builder()
                .id(UUID.randomUUID())
                .excursionRef(ExcursionRef.of(UUID.randomUUID(), "sunset-cruise", supplierId))
                .customerState(CustomerState.of(CustomerState.Status.CONFIRMED,
                        Instant.parse("2026-08-01T09:00:00Z"), null, null))
                .supplierState(com.example.demo.fulfilment.internal.domain.lifecycle.SupplierState.of(
                        com.example.demo.fulfilment.internal.domain.lifecycle.SupplierState.Status.DRAFT,
                        Instant.parse("2026-08-01T09:00:00Z"), null, null))
                .schedule(Schedule.of(DEPARTED.toLocalDate(), "09:00", DEPARTED, "Africa/Cairo"))
                .build();
        ExcursionBooking booking = ExcursionBooking.builder()
                .id(UUID.randomUUID())
                .reference(BookingReference.of("BKG-ANNOUNCE"))
                .ownerId(OWNER)
                .agreementStatus(AgreementStatus.LIVE)
                .createdAt(Instant.parse("2026-08-01T09:00:00Z"))
                .payments(List.of())
                .trip(trip)
                .build();

        booking.operate(null, new ServiceOperation.MoveSupplier(
                com.example.demo.fulfilment.internal.domain.lifecycle.SupplierState.Status.SENT,
                "sent by mail", AT, UUID.randomUUID(), ActorRole.ADMIN));

        assertThat(queued(booking)).singleElement()
                .isInstanceOfSatisfying(com.example.demo.fulfilment.FulfilmentEvent.SupplierStateMoved.class,
                        event -> {
                            assertThat(event.reference()).isEqualTo("BKG-ANNOUNCE");
                            assertThat(event.supplierId()).isEqualTo(supplierId);
                            assertThat(event.to())
                                    .isEqualTo(com.example.demo.fulfilment.FulfilmentEvent.SupplierStatus.SENT);
                        });
    }

    @Test
    void blockingAnnouncesTheFreezeExactlyOnce() {
        ExcursionBooking booking = booking();

        booking.block(AT, UUID.randomUUID());
        booking.block(AT.plusSeconds(60), UUID.randomUUID()); // a double-click freezes nothing new

        assertThat(queued(booking))
                .filteredOn(com.example.demo.fulfilment.FulfilmentEvent.BookingBlocked.class::isInstance)
                .singleElement()
                .isInstanceOfSatisfying(com.example.demo.fulfilment.FulfilmentEvent.BookingBlocked.class,
                        event -> assertThat(event.reference()).isEqualTo("BKG-ANNOUNCE"));
    }
}
