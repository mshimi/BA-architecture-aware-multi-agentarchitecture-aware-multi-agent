package com.example.demo.fulfilment.internal.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.demo.fulfilment.internal.domain.agreement.AgreementStatus;
import com.example.demo.fulfilment.internal.domain.agreement.BookingReference;
import com.example.demo.fulfilment.internal.domain.agreement.BookingRepository;
import com.example.demo.fulfilment.internal.domain.excursion.ExcursionBooking;
import com.example.demo.fulfilment.internal.domain.excursion.ExcursionRef;
import com.example.demo.fulfilment.internal.domain.excursion.Trip;
import com.example.demo.fulfilment.internal.domain.lifecycle.CustomerState;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * The review stamp through the public gateway: it lands once with the clock's moment, a redelivery changes
 * nothing (first write wins), and an unknown reference no-ops instead of throwing — the review row is the
 * truth, this stamp merely derived.
 */
class FulfilmentGatewayImplTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-08-10T12:00:00Z"), ZoneOffset.UTC);

    private final BookingRepository bookings = mock(BookingRepository.class);
    private final FulfilmentGatewayImpl gateway = new FulfilmentGatewayImpl(bookings, CLOCK);

    private static ExcursionBooking booking(Trip trip) {
        return ExcursionBooking.builder()
                .id(UUID.randomUUID())
                .reference(BookingReference.of("BKG-STAMP"))
                .ownerId(UUID.randomUUID())
                .agreementStatus(AgreementStatus.LIVE)
                .createdAt(Instant.parse("2026-08-01T09:00:00Z"))
                .payments(List.of())
                .trip(trip)
                .build();
    }

    private static Trip completedTrip() {
        return Trip.builder()
                .id(UUID.randomUUID())
                .excursionRef(ExcursionRef.of(UUID.randomUUID(), "sunset-cruise", UUID.randomUUID()))
                .customerState(CustomerState.of(CustomerState.Status.COMPLETED,
                        Instant.parse("2026-08-09T18:00:00Z"), null, null))
                .build();
    }

    @Test
    void theStampLandsOnceWithTheClocksMomentAndIsSaved() {
        Trip trip = completedTrip();
        ExcursionBooking booking = booking(trip);
        when(bookings.findByReference("BKG-STAMP")).thenReturn(Optional.of(booking));

        gateway.recordExcursionReviewed("BKG-STAMP", 4);

        assertThat(trip.reviewRating()).isEqualTo(4);
        assertThat(trip.reviewedAt()).isEqualTo(CLOCK.instant());
        verify(bookings).save(booking);
    }

    @Test
    void aRedeliveryChangesNothingFirstWriteWins() {
        Trip trip = completedTrip();
        ExcursionBooking booking = booking(trip);
        when(bookings.findByReference("BKG-STAMP")).thenReturn(Optional.of(booking));

        gateway.recordExcursionReviewed("BKG-STAMP", 5);
        gateway.recordExcursionReviewed("BKG-STAMP", 1);

        assertThat(trip.reviewRating()).isEqualTo(5);
    }

    @Test
    void anUnknownReferenceIsANoOpNotAFailure() {
        when(bookings.findByReference("BKG-GONE")).thenReturn(Optional.empty());

        gateway.recordExcursionReviewed("BKG-GONE", 3);

        verify(bookings, never()).save(any());
    }
}
