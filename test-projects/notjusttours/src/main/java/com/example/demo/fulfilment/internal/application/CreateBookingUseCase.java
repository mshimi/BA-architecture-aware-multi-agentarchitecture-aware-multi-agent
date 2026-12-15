package com.example.demo.fulfilment.internal.application;

import com.example.demo.fulfilment.internal.application.factory.ExcursionBookingFactory;
import com.example.demo.fulfilment.internal.application.factory.ExcursionSnapshotAssembler;
import com.example.demo.fulfilment.internal.application.factory.TransferBookingFactory;
import com.example.demo.cart.PaidOrder;
import com.example.demo.fulfilment.internal.application.listener.OrderPaidListener;
import com.example.demo.fulfilment.internal.domain.agreement.Booking;
import com.example.demo.fulfilment.internal.domain.agreement.BookingReferences;
import com.example.demo.fulfilment.internal.domain.agreement.BookingRepository;
import com.example.demo.payment.PaymentGateway;
import com.example.demo.shared.domain.money.Currency;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import com.example.demo.shared.annotations.UseCase;
import org.springframework.transaction.annotation.Transactional;

/**
 * Mints the bookings a paid order is owed — one booking per order line, each with a fresh {@code BKG-}
 * reference: an {@code ExcursionBooking} for an excursion line, a {@code TransferBooking} for a transfer line.
 * The mapping itself lives in {@link ExcursionBookingFactory} and {@link TransferBookingFactory}; this class is
 * only the policy — iterate the lines, mint, save. An excursion line additionally freezes the catalog's display
 * snapshot ({@link ExcursionSnapshotAssembler}) — the excursion as the customer saw it, kept renderable however
 * the catalog changes afterwards.
 *
 * <p>The fulfilment module is the sole minter — the old {@code booking} module has been deleted.
 */
@UseCase("fulfilmentCreateBookingUseCase")
public class CreateBookingUseCase {

    private final BookingRepository bookings;
    private final BookingReferences references;
    private final ExcursionSnapshotAssembler snapshots;
    private final PaymentGateway payments;
    private final Clock clock;

    CreateBookingUseCase(BookingRepository bookings, BookingReferences references,
            ExcursionSnapshotAssembler snapshots, PaymentGateway payments, Clock clock) {
        this.bookings = bookings;
        this.references = references;
        this.snapshots = snapshots;
        this.payments = payments;
        this.clock = clock;
    }

    /** Create every booking {@code order} is owed. */
    @Transactional
    public void execute(PaidOrder order) {
        Instant now = clock.instant();
        BigDecimal eurRate = eurRate(order.paymentIntentRef());
        for (PaidOrder.Item item : order.items()) {
            Booking booking = switch (item) {
                case PaidOrder.ExcursionItem excursion ->
                        ExcursionBookingFactory.mint(order, excursion,
                                snapshots.assemble(excursion.excursionId(), now).orElse(null),
                                references.next(), now, eurRate);
                case PaidOrder.TransferItem transfer ->
                        TransferBookingFactory.mint(order, transfer, references.next(), now, eurRate);
            };
            bookings.save(booking);
        }
    }

    /**
     * The charge→EUR rate Stripe settled this order's payment at — the factual rate off the recorded
     * settlement, {@code ONE} for a charge already made in EUR, {@code null} when no settlement is readable
     * (the EUR figures then stay unrecorded rather than being computed from a rate table).
     */
    private BigDecimal eurRate(String sessionId) {
        return payments.settlementFor(sessionId)
                .filter(settlement -> settlement.net() != null && settlement.net().currency() == Currency.EUR)
                .map(settlement -> settlement.exchangeRate() == null ? BigDecimal.ONE : settlement.exchangeRate())
                .orElse(null);
    }
}
