package com.example.demo.fulfilment.internal.application.usecase.excursion.impl;

import com.example.demo.fulfilment.BookingException;
import com.example.demo.fulfilment.internal.application.usecase.excursion.ChangeMeetingPoint;
import com.example.demo.fulfilment.internal.domain.agreement.Booking;
import com.example.demo.fulfilment.internal.domain.agreement.BookingKind;
import com.example.demo.fulfilment.internal.domain.agreement.BookingRepository;
import com.example.demo.fulfilment.internal.domain.excursion.ExcursionBooking;
import com.example.demo.fulfilment.internal.domain.excursion.MeetingPoint;
import com.example.demo.shared.annotations.UseCase;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * The application side of {@link ChangeMeetingPoint}: load, kind-check, ask the aggregate, save. The domain
 * refuses over a standing pickup, an empty point, and closed/blocked work; nothing is announced yet — the
 * actions doc records that gap as exactly where a "we have moved your meeting point" message will hang.
 */
@UseCase("fulfilmentChangeMeetingPoint")
class ChangeMeetingPointUseCase implements ChangeMeetingPoint {

    private final BookingRepository bookings;

    ChangeMeetingPointUseCase(BookingRepository bookings) {
        this.bookings = bookings;
    }

    @Override
    @Transactional
    public void change(String bookingReference, MeetingPoint moved, UUID operatorId) {
        Booking booking = bookings.findByReference(bookingReference)
                .orElseThrow(() -> new BookingException.BookingNotFound(bookingReference));
        if (!(booking instanceof ExcursionBooking excursion)) {
            throw new BookingException.WrongKind(bookingReference, BookingKind.EXCURSION, booking.kind());
        }
        excursion.changeMeetingPoint(moved);
        bookings.save(booking);
    }
}
