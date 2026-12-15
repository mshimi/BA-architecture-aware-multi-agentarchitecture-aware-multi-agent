package com.example.demo.credit.internal.web.customer;

import com.example.demo.credit.internal.application.PayoutRequests;
import com.example.demo.credit.internal.domain.PayoutRequest;
import com.example.demo.security.CurrentCustomer;
import com.example.demo.security.UserRole;
import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.domain.money.Money;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * The customer asks for their refundable credit back in money ({@code /api/customer/credit/payout-requests},
 * ROLE_CUSTOMER via the global rule). Asking HOLDS the amount — it vanishes from the spendable balance the
 * moment the request exists, and comes back only if the request is rejected or withdrawn. Always the
 * caller's own: the customer id comes from the principal, and a foreign request id reads as not found.
 */
@RestController
@RequestMapping("/api/customer/credit/payout-requests")
class PayoutRequestCustomerController {

    private final PayoutRequests payouts;

    PayoutRequestCustomerController(PayoutRequests payouts) {
        this.payouts = payouts;
    }

    @GetMapping
    List<PayoutRequestView> mine(@CurrentCustomer UserRole.CustomerRole customer) {
        return payouts.listFor(customer.id()).stream().map(PayoutRequestView::of).toList();
    }

    /**
     * Open a request. Refused whole ({@code 409 INSUFFICIENT_REFUNDABLE_CREDIT}) when the free refundable
     * credit in the asked currency does not cover it — goodwill never counts, and there is no FX: the ask is
     * settled in the currency the credit is actually in.
     */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    PayoutRequestView request(@CurrentCustomer UserRole.CustomerRole customer,
            @org.springframework.web.bind.annotation.RequestHeader("Idempotency-Key") String idempotencyKey,
            @Valid @RequestBody RequestPayoutBody body) {
        // The double-click was the worst repeat here: two requests HOLD the refundable balance twice.
        // Required header, shared claims — docs/features/idempotency-keys.md.
        return PayoutRequestView.of(payouts.request(customer.id(),
                Money.of(body.amount(), body.currency()), body.destination(), idempotencyKey));
    }

    /** Take an undecided ask back — the held money is spendable again immediately. */
    @PostMapping("/{id}/withdraw")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void withdraw(@CurrentCustomer UserRole.CustomerRole customer, @PathVariable UUID id) {
        payouts.withdraw(customer.id(), id);
    }

    record RequestPayoutBody(
            @NotNull @DecimalMin("0.01") BigDecimal amount,
            @NotNull Currency currency,
            @NotBlank @Size(max = 500) String destination) {
    }

    record PayoutRequestView(UUID id, BigDecimal amount, Currency currency, String destination,
            PayoutRequest.Status status, String decisionNote, Instant requestedAt, Instant decidedAt) {

        static PayoutRequestView of(PayoutRequest request) {
            return new PayoutRequestView(request.id(), request.amount().amount(),
                    request.amount().currency(), request.destination(), request.status(),
                    request.decisionNote(), request.requestedAt(), request.decidedAt());
        }
    }
}
