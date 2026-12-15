package com.example.demo.credit.internal.application.listener;

import com.example.demo.credit.internal.application.RefundOwedMoney;
import com.example.demo.fulfilment.FulfilmentEvent;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * Money fulfilment says a customer is owed goes back onto their account.
 *
 * <p>{@code @ApplicationModuleListener} — async, its own transaction, after the cancellation has committed.
 * The event is written to {@code event_publication} before this runs, so a refund that fails here is retried
 * rather than lost: the customer is owed the money whether or not this module was up when the booking was
 * cancelled.
 *
 * <p>Which makes idempotency load-bearing rather than defensive. A retry that refunded a second time would
 * double it silently, so the whole act is keyed on the event's own {@code owedId} — minted once when the event
 * was registered and replayed byte for byte.
 *
 * <p>The listener decides nothing. Where the money lands — back onto the lots that funded the booking, or as a
 * new refundable lot — is {@link RefundOwedMoney}'s judgement, made from the spend it can find. All that
 * happens here is a translation from fulfilment's words into credit's.
 */
@Component
class FulfilmentOwedMoneyListener {

    private final RefundOwedMoney refunds;

    FulfilmentOwedMoneyListener(RefundOwedMoney refunds) {
        this.refunds = refunds;
    }

    @ApplicationModuleListener
    void on(FulfilmentEvent.CustomerOwedMoney event) {
        refunds.refund(new RefundOwedMoney.Owed(event.owedId(), event.ownerId(), event.orderId(),
                event.reference(), event.amount(), event.ofWhichWasCredit(), event.by(), reasonFor(event)));
    }

    /** What the customer's statement will say this line is. */
    private static String reasonFor(FulfilmentEvent.CustomerOwedMoney event) {
        String note = event.note() == null || event.note().isBlank() ? null : event.note().trim();
        String base = switch (event.reason()) {
            case CANCELLATION -> "booking " + event.reference() + " cancelled";
            case PICKUP_CANCELLATION -> "hotel pickup on " + event.reference() + " cancelled";
            case RIDE_CANCELLATION -> "a drive on " + event.reference() + " cancelled";
            case COMPENSATION -> "compensation for " + event.reference();
            case SALES_REDUCED -> "price of " + event.reference() + " reduced";
            // Deliberately not "no-show": the customer's own surfaces never say the word (their view keeps
            // reading CONFIRMED), and the statement is a customer surface. A refund is what they see.
            case NO_SHOW_REFUND -> "refund on " + event.reference();
        };
        return note == null ? base : base + " — " + note;
    }
}
