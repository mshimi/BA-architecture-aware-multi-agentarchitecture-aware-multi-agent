package com.example.demo.cart.internal.external;

import com.example.demo.payment.PaymentGateway;
import com.example.demo.shared.domain.Result;
import com.example.demo.shared.domain.money.Money;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Anti-corruption gateway over the {@code payment} module's command port — the single place the booking module opens,
 * re-mounts and cancels a checkout session. Wraps {@link PaymentGateway} and maps to booking-owned {@link Line} /
 * {@link Session} / {@link Failure} (the paid/failed outcome comes back the other way as a {@code PaymentEvent},
 * handled by a listener — that inbound edge is not part of this gateway).
 */
@Component("cartPaymentsGateway")
public class PaymentsGateway {

    private final PaymentGateway payments;

    PaymentsGateway(PaymentGateway payments) {
        this.payments = payments;
    }

    /** Open a checkout session for {@code orderId} charging {@code amount}. */
    public Result<Session, Failure> openCheckout(UUID orderId, String reference, Money amount, String customerEmail,
            Instant payUntil, String successUrl, String cancelUrl, List<Line> lines) {
        List<PaymentGateway.Request.Line> gatewayLines = lines.stream()
                .map(line -> new PaymentGateway.Request.Line(line.excursionSlug(), line.amount()))
                .toList();
        PaymentGateway.Request request = new PaymentGateway.Request(
                orderId, reference, amount, customerEmail, payUntil, successUrl, cancelUrl, gatewayLines);
        return payments.createCheckoutSession(request).fold(
                session -> Result.<Session, Failure>success(new Session(session.sessionId(), session.clientSecret())),
                failure -> Result.<Session, Failure>failure(toFailure(failure)));
    }

    /** The client secret of an already-open session, or empty when it no longer exists / is no longer payable. */
    public Optional<String> clientSecretFor(String sessionId) {
        return payments.clientSecretFor(sessionId);
    }

    /** Cancel a live session (idempotent). */
    public void cancelSession(String sessionId) {
        payments.cancelSession(sessionId);
    }

    /**
     * Reconcile a stranded session against the provider (the startup sweep for missed webhooks): {@link Paid} with
     * the processor fee when it was actually paid, else {@link NotPaid}. Settling the payment record is the payment
     * module's concern; this only reports the outcome.
     */
    public ReconcileOutcome reconcile(String sessionId) {
        return switch (payments.reconcile(sessionId)) {
            case PaymentGateway.Paid paid -> new Paid(paid.fee());
            case PaymentGateway.NotPaid ignored -> new NotPaid();
        };
    }

    private static Failure toFailure(PaymentGateway.Failure failure) {
        return switch (failure) {
            case INVALID_AMOUNT -> Failure.INVALID_AMOUNT;
            case GATEWAY_ERROR -> Failure.GATEWAY_ERROR;
        };
    }

    /** One priced order line shown on the payment: an excursion by its {@code slug} (null for other services) + cost. */
    public record Line(String excursionSlug, Money amount) {
    }

    /** The opened session: the gateway session id (the order's payment reference) and the frontend {@code clientSecret}. */
    public record Session(String sessionId, String clientSecret) {
    }

    /** Why a session could not be opened. */
    public enum Failure {
        INVALID_AMOUNT,
        GATEWAY_ERROR
    }

    /** The outcome of reconciling a stranded session: paid (with the processor fee) or not. */
    public sealed interface ReconcileOutcome permits Paid, NotPaid {
    }

    /** The session was paid; {@code fee} is the processor fee in the charge currency. */
    public record Paid(Money fee) implements ReconcileOutcome {
    }

    /** The session was not paid (or its status could not be determined). */
    public record NotPaid() implements ReconcileOutcome {
    }
}
