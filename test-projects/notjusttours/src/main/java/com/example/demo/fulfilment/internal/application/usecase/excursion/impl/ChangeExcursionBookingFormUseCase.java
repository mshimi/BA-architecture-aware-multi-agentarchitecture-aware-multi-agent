package com.example.demo.fulfilment.internal.application.usecase.excursion.impl;

import com.example.demo.fulfilment.BookingException;
import com.example.demo.fulfilment.internal.application.usecase.excursion.ChangeExcursionBookingForm;
import com.example.demo.fulfilment.internal.domain.agreement.Booking;
import com.example.demo.fulfilment.internal.domain.agreement.BookingKind;
import com.example.demo.fulfilment.internal.domain.agreement.BookingRepository;
import com.example.demo.fulfilment.internal.domain.cancellation.ActorRole;
import com.example.demo.fulfilment.internal.domain.excursion.ExcursionBooking;
import com.example.demo.fulfilment.internal.domain.service.ServiceOperation;
import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.time.BusinessTime;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * The application side of {@link ChangeExcursionBookingForm}: load owner-scoped, hand each answer to the
 * aggregate through {@code operate} — where the frozen amendment rule gates a {@code CUSTOMER} per answer —
 * and save once. A refused line throws out of the transaction, so the lines already applied roll back with
 * it: the form lands whole or not at all.
 */
@UseCase("fulfilmentChangeExcursionBookingForm")
class ChangeExcursionBookingFormUseCase implements ChangeExcursionBookingForm {

    private final BookingRepository bookings;
    private final Clock clock;

    ChangeExcursionBookingFormUseCase(BookingRepository bookings, Clock clock) {
        this.bookings = bookings;
        this.clock = clock;
    }

    @Override
    @Transactional
    public void change(String bookingReference, List<Answer> answers, UUID customerId) {
        Booking booking = bookings.findByReference(bookingReference)
                .filter(found -> found.isOwnedBy(customerId))
                .orElseThrow(() -> new BookingException.BookingNotFound(bookingReference));
        if (!(booking instanceof ExcursionBooking excursion)) {
            throw new BookingException.WrongKind(bookingReference, BookingKind.EXCURSION, booking.kind());
        }
        // The amendment cut-off is "so many hours before the start", measured in the trip's own zone — the same
        // reason cancellation deadlines are. A trip with no resolved schedule falls back to the business zone.
        LocalDateTime now = BusinessTime.now(clock,
                excursion.trip() == null || excursion.trip().schedule() == null
                        ? null : excursion.trip().schedule().zone());
        Instant at = clock.instant();
        for (Answer answer : answers) {
            excursion.operate(null, new ServiceOperation.AnswerBookingField(answer.code(),
                    answer.participantIndex(), answer.value(), now, at, customerId, ActorRole.CUSTOMER));
        }
        bookings.save(excursion);
    }
}
