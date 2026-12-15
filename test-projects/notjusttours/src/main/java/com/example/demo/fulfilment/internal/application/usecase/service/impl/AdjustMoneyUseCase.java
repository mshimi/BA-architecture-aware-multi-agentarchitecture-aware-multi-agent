package com.example.demo.fulfilment.internal.application.usecase.service.impl;

import com.example.demo.fulfilment.BookingException;
import com.example.demo.fulfilment.internal.application.usecase.service.AdjustMoney;
import com.example.demo.fulfilment.internal.domain.agreement.Booking;
import com.example.demo.fulfilment.internal.domain.agreement.BookingRepository;
import com.example.demo.fulfilment.internal.domain.cancellation.ActorRole;
import com.example.demo.fulfilment.internal.domain.money.AdjustmentOutcome;
import com.example.demo.fulfilment.internal.domain.money.MoneyAdjustment;
import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.money.Money;
import java.time.Clock;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * The application side of {@link AdjustMoney}: load, hand the shape to {@code Booking.adjust}, save. The
 * aggregate restates the service's figure, absorbs the delta into its own totals, appends the history entry
 * on the side that moved, and — on a downward sales move — queues {@code CustomerOwedMoney}; the save is
 * what publishes it, in the same transaction as the restated figure.
 */
@UseCase("fulfilmentAdjustMoney")
class AdjustMoneyUseCase implements AdjustMoney {

    private final BookingRepository bookings;
    private final Clock clock;

    AdjustMoneyUseCase(BookingRepository bookings, Clock clock) {
        this.bookings = bookings;
        this.clock = clock;
    }

    @Override
    @Transactional
    public AdjustmentOutcome setSales(String bookingReference, UUID serviceId, Money to, String reason,
            UUID operatorId) {
        return adjust(bookingReference, serviceId,
                new MoneyAdjustment.SetSales(to, clock.instant(), operatorId, ActorRole.ADMIN, reason));
    }

    @Override
    @Transactional
    public AdjustmentOutcome setCost(String bookingReference, UUID serviceId, Money to, String reason,
            UUID operatorId) {
        return adjust(bookingReference, serviceId,
                new MoneyAdjustment.SetCost(to, clock.instant(), operatorId, ActorRole.ADMIN, reason));
    }

    @Override
    @Transactional
    public AdjustmentOutcome reduceCost(String bookingReference, UUID serviceId, Money amount, String reason,
            UUID operatorId) {
        return adjust(bookingReference, serviceId,
                new MoneyAdjustment.ReduceCost(amount, clock.instant(), operatorId, ActorRole.ADMIN, reason));
    }

    @Override
    @Transactional
    public AdjustmentOutcome compensate(String bookingReference, UUID serviceId, Money amount, String reason,
            UUID operatorId) {
        return adjust(bookingReference, serviceId,
                new MoneyAdjustment.Compensate(amount, clock.instant(), operatorId, ActorRole.ADMIN, reason));
    }

    private AdjustmentOutcome adjust(String bookingReference, UUID serviceId, MoneyAdjustment adjustment) {
        Booking booking = bookings.findByReference(bookingReference)
                .orElseThrow(() -> new BookingException.BookingNotFound(bookingReference));
        AdjustmentOutcome outcome = booking.adjust(serviceId, adjustment);
        bookings.save(booking);
        return outcome;
    }
}
