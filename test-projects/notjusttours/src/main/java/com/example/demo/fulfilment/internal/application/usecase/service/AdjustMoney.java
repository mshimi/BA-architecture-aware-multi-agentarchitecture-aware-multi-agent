package com.example.demo.fulfilment.internal.application.usecase.service;

import com.example.demo.fulfilment.internal.domain.money.AdjustmentOutcome;
import com.example.demo.shared.domain.money.Money;
import java.util.UUID;

/**
 * Restate what one service is worth — four verbs on one interface because they are four shapes of one act,
 * and the domain keeps them apart for the audit's sake ({@code MoneyAdjustment}): a renegotiated rate is not
 * a goodwill gesture, and flattening them into "set the number" would lose why it moved.
 *
 * <p>Every method demands a reason — a figure that moved without one is the first question asked when the
 * month does not balance. The service restates its own figure and the booking absorbs the DELTA (its total
 * spans everything beneath it); a downward sales move on a paid booking raises
 * {@code FulfilmentEvent.CustomerOwedMoney} from inside the aggregate — the use case only loads, asks and
 * saves.
 */
public interface AdjustMoney {

    /** What the customer pays becomes {@code to}. The supplier side is untouched. */
    AdjustmentOutcome setSales(String bookingReference, UUID serviceId, Money to, String reason,
            UUID operatorId);

    /** What the supplier is owed becomes {@code to} — a renegotiated rate, a corrected quote. */
    AdjustmentOutcome setCost(String bookingReference, UUID serviceId, Money to, String reason,
            UUID operatorId);

    /** The supplier is owed {@code amount} less — a deduction decided without looking the figure up. */
    AdjustmentOutcome reduceCost(String bookingReference, UUID serviceId, Money amount, String reason,
            UUID operatorId);

    /** The customer is charged {@code amount} less — a complaint settled, a promise not kept. */
    AdjustmentOutcome compensate(String bookingReference, UUID serviceId, Money amount, String reason,
            UUID operatorId);
}
