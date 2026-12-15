package com.example.demo.credit.internal.external;

import com.example.demo.payment.PaymentGateway;
import com.example.demo.shared.domain.money.Money;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * Anti-corruption gateway over the {@code payment} module's port — the single place credit reads payment
 * facts, and it reads exactly one: whether a refund with a given reference was actually made.
 *
 * <p>Exists so a cash-out can verify before it writes. The credit ledger records that money went back to the
 * customer; the payment module is where the money actually moves; this edge is the question "did it?" asked
 * across the boundary. One-directional ({@code credit → payment}, the same direction cart already opened) and
 * payment listens to nobody, so no cycle.
 */
@Component("creditPaymentsGateway")
public class PaymentsGateway {

    private final PaymentGateway payments;

    PaymentsGateway(PaymentGateway payments) {
        this.payments = payments;
    }

    /** The recorded refund behind {@code refundRef} — empty when no such refund was ever made. */
    public Optional<Refund> refundFor(String refundRef) {
        return payments.refundFor(refundRef)
                .map(record -> new Refund(record.refundRef(), record.amount(), record.actualEur(),
                        record.confirmed()));
    }

    /**
     * What credit needs to know about one payment refund: what moved, the EUR cash the admin stated where
     * the charge was not in EUR, and whether Stripe has confirmed it. The rest of the record (session,
     * order, booking) stays payment's business.
     */
    public record Refund(String refundRef, Money amount, Money actualEur, boolean confirmed) {
    }
}
