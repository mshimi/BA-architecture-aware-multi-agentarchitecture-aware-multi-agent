package com.example.demo.payment.internal;

import com.example.demo.payment.PaymentGateway;
import com.example.demo.shared.domain.Result;
import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.domain.money.Money;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Admin surface for moving payment cash ({@code /api/admin/payments/**}, ROLE_ADMIN via the global admin
 * rule). One command today: refund part or all of a paid session's charge — the cash half of a refund whose
 * figures were decided upstream (a cancellation settlement, a complaint adjustment). The admin enters both
 * the charge-currency amount and the EUR cash figure, exactly like the finance settlement commands, and
 * names the booking whose ledger the refund settles against.
 *
 * <p><strong>Replay-safe end to end on {@code refundRef}:</strong> it keys Stripe's idempotency guard here
 * and finance's {@code CLIENT_REFUND:<ref>} dedupe downstream. Retrying a command is safe; a second,
 * distinct refund needs a new ref.
 *
 * <p>The order deliberately stays {@code PAID}: a refund is a finance fact about money returned, not an
 * order-lifecycle transition — the booking side was already settled by whatever decided the refund.
 */
@RestController
@RequestMapping("/api/admin/payments")
class PaymentAdminController {

    private final PaymentGateway payments;

    PaymentAdminController(PaymentGateway payments) {
        this.payments = payments;
    }

    @PostMapping("/refunds")
    ResponseEntity<RefundResponse> refund(@Valid @RequestBody RefundCommand command) {
        Money amount = Money.of(command.amount(), command.currency());
        Money actualEur = Money.of(command.actualEur(), Currency.EUR);
        Result<PaymentGateway.RefundResult, PaymentGateway.RefundFailure> result = payments.refund(
                new PaymentGateway.RefundRequest(command.sessionId(), command.bookingReference(), amount,
                        actualEur, command.refundRef(), command.reason()));
        return switch (result) {
            case Result.Success<PaymentGateway.RefundResult, PaymentGateway.RefundFailure> success ->
                    ResponseEntity.ok(new RefundResponse(success.value().providerRefundId(),
                            success.value().amount().amount(), success.value().amount().currency().code()));
            case Result.Failure<PaymentGateway.RefundResult, PaymentGateway.RefundFailure> failure ->
                    switch (failure.error()) {
                        case NOT_REFUNDABLE -> ResponseEntity.status(HttpStatus.CONFLICT).build();
                        case INVALID_AMOUNT -> ResponseEntity.unprocessableEntity().build();
                        case GATEWAY_ERROR -> ResponseEntity.status(HttpStatus.BAD_GATEWAY).build();
                    };
        };
    }

    /**
     * @param sessionId        the Stripe checkout session whose charge is refunded
     * @param bookingReference the booking whose ledger the refund settles against
     * @param amount / currency the refund in the charge currency
     * @param actualEur        the EUR cash leaving the bank (equal to {@code amount} for a EUR charge)
     * @param refundRef        the decision's stable key (complaint / cancellation id) — replays are no-ops
     */
    record RefundCommand(
            @NotBlank String sessionId,
            @NotBlank String bookingReference,
            @NotNull @Positive BigDecimal amount,
            @NotNull Currency currency,
            @NotNull @Positive BigDecimal actualEur,
            @NotBlank String refundRef,
            String reason) {
    }

    record RefundResponse(String providerRefundId, BigDecimal amount, String currency) {
    }
}
