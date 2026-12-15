package com.example.demo.fulfilment.internal.application.usecase.service.impl;

import com.example.demo.fulfilment.BookingException;
import com.example.demo.fulfilment.internal.application.usecase.service.OperateService;
import com.example.demo.fulfilment.internal.domain.agreement.Booking;
import com.example.demo.fulfilment.internal.domain.agreement.BookingRepository;
import com.example.demo.fulfilment.internal.domain.cancellation.ActorRole;
import com.example.demo.fulfilment.internal.domain.lifecycle.SupplierState;
import com.example.demo.fulfilment.internal.domain.service.OperationOutcome;
import com.example.demo.fulfilment.internal.domain.service.ServiceOperation;
import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.money.Money;
import com.example.demo.shared.domain.time.BusinessTime;
import java.time.Clock;
import java.time.LocalTime;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * The application side of {@link OperateService}: each method is load, build the command, hand it to
 * {@code Booking.operate} — the aggregate's single entry, where apply and announce cannot be separated —
 * and save. The domain owns every rule (the closed/blocked refusal, the ladders, the moment gates, the
 * amendment window); what this class adds is only what the domain deliberately does not know: the clock,
 * the actor, and the transaction.
 *
 * <p><strong>The save is not optional.</strong> {@code operate} only queues whatever the outcome announces;
 * {@code BookingRepository.save} is what publishes — an operation left to a dirty-check flush would move
 * the data and tell nobody.
 */
@UseCase("fulfilmentOperateService")
class OperateServiceUseCase implements OperateService {

    private final BookingRepository bookings;
    private final Clock clock;

    OperateServiceUseCase(BookingRepository bookings, Clock clock) {
        this.bookings = bookings;
        this.clock = clock;
    }

    @Override
    @Transactional
    public OperationOutcome moveSupplier(String bookingReference, UUID serviceId, SupplierState.Status to,
            String note, UUID operatorId) {
        return operate(bookingReference, serviceId,
                new ServiceOperation.MoveSupplier(to, note, clock.instant(), operatorId, ActorRole.ADMIN));
    }

    @Override
    @Transactional
    public OperationOutcome complete(String bookingReference, UUID serviceId, String note, UUID operatorId) {
        return operate(bookingReference, serviceId, new ServiceOperation.Complete(note,
                BusinessTime.now(clock), clock.instant(), operatorId, ActorRole.ADMIN));
    }

    @Override
    @Transactional
    public OperationOutcome markNoShow(String bookingReference, UUID serviceId, Money refundToCustomer,
            Money stillOwedToSupplier, String note, UUID operatorId) {
        return operate(bookingReference, serviceId, new ServiceOperation.MarkNoShow(refundToCustomer,
                stillOwedToSupplier, note, BusinessTime.now(clock), clock.instant(), operatorId,
                ActorRole.ADMIN));
    }

    @Override
    @Transactional
    public OperationOutcome answerBookingField(String bookingReference, UUID serviceId, String code,
            int participantIndex, String value, UUID actorId, ActorRole role) {
        return operate(bookingReference, serviceId, new ServiceOperation.AnswerBookingField(code,
                participantIndex, value, BusinessTime.now(clock), clock.instant(), actorId, role));
    }

    @Override
    @Transactional
    public OperationOutcome setPickupTime(String bookingReference, UUID serviceId, LocalTime time,
            String note, UUID operatorId) {
        return operate(bookingReference, serviceId,
                new ServiceOperation.SetPickupTime(time, note, clock.instant(), operatorId, ActorRole.ADMIN));
    }

    @Override
    @Transactional
    public OperationOutcome acknowledgePickupChange(String bookingReference, UUID serviceId, String note,
            UUID operatorId) {
        return operate(bookingReference, serviceId, new ServiceOperation.AcknowledgePickupChange(note,
                clock.instant(), operatorId, ActorRole.ADMIN));
    }

    private OperationOutcome operate(String bookingReference, UUID serviceId, ServiceOperation op) {
        Booking booking = bookings.findByReference(bookingReference)
                .orElseThrow(() -> new BookingException.BookingNotFound(bookingReference));
        OperationOutcome outcome = booking.operate(serviceId, op);
        bookings.save(booking);
        return outcome;
    }
}
