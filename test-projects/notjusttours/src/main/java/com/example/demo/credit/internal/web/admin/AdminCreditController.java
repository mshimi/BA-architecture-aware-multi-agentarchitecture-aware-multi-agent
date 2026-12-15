package com.example.demo.credit.internal.web.admin;

import com.example.demo.credit.internal.application.AdministerCredit;
import com.example.demo.credit.internal.application.GrantCredit;
import com.example.demo.credit.internal.domain.GrantSource;
import com.example.demo.credit.internal.queries.CreditStatementReader;
import com.example.demo.credit.internal.queries.CreditStatementView;
import com.example.demo.security.CurrentAdmin;
import com.example.demo.security.UserRole;
import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.domain.money.Money;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;
import java.util.UUID;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * What an operator can do to a customer's credit ({@code /api/admin/credit}; ROLE_ADMIN).
 *
 * <p>Every mutation answers with the statement afterwards, so the screen shows what actually happened rather
 * than what it assumed would. On a ledger that is not a convenience: an operator who grants €40 and sees the
 * new lot appear, with its expiry, has confirmation the money exists in the shape they meant.
 *
 * <p><strong>The caller supplies the idempotency key.</strong> Granting is the one act here with no natural
 * one — a cash-out is keyed on its lot, which can only happen once, but nothing about "give this customer €40"
 * distinguishes a double-click from a second, deliberate gift. So the client mints a {@code commandId} per
 * button press and it becomes the key. Generating one here would defeat the point: the retry would carry a
 * different key and grant twice.
 */
@RestController
@RequestMapping("/api/admin/credit")
@Validated
class AdminCreditController {

    private final CreditStatementReader statements;
    private final GrantCredit grants;
    private final AdministerCredit administration;

    AdminCreditController(CreditStatementReader statements, GrantCredit grants,
            AdministerCredit administration) {
        this.statements = statements;
        this.grants = grants;
        this.administration = administration;
    }

    /** One customer's whole position — lots, history, and what is frozen. */
    @GetMapping("/{customerId}")
    CreditStatementView statement(@PathVariable UUID customerId,
            @RequestParam(defaultValue = "EUR") Currency currency) {
        return statements.forCustomer(customerId, currency);
    }

    /**
     * Give a customer goodwill.
     *
     * <p>Always {@link GrantSource#GOODWILL} — this endpoint cannot mint a cancellation refund, and that is
     * deliberate. A refund is the customer's own money coming back, which means it never expires and can be
     * cashed out; letting an operator hand-write one would put a cashable, permanent balance behind a text
     * field. Refunds arrive from fulfilment, keyed to the booking that owed them.
     */
    @PostMapping("/{customerId}/goodwill")
    CreditStatementView grantGoodwill(@CurrentAdmin UserRole.AdminRole admin, @PathVariable UUID customerId,
            @RequestBody GoodwillRequest request) {
        grants.grant(customerId, Money.of(request.amount(), request.currency()), GrantSource.GOODWILL, null,
                "GRANT:ADMIN:" + request.commandId(), admin.id(), request.reason());
        return statements.forCustomer(customerId, request.currency());
    }

    /**
     * Pay one lot back in money.
     *
     * <p>The payout happens first, through the payment module, and its reference comes in here. Nothing on
     * this endpoint moves money — it records that money moved, which is why it will not accept a blank
     * reference.
     */
    @PostMapping("/{customerId}/lots/{lotId}/cash-out")
    CashOutResponse cashOut(@CurrentAdmin UserRole.AdminRole admin, @PathVariable UUID customerId,
            @PathVariable UUID lotId, @RequestBody CashOutRequest request) {
        Money paid = administration.cashOut(customerId, lotId, request.payoutRef(), admin.id(),
                request.note());
        return new CashOutResponse(paid.amount(), paid.currency().name(),
                statements.forCustomer(customerId, paid.currency()));
    }

    /** Freeze an account. Nothing moves in or out, and the balance reads as nothing spendable. */
    @PostMapping("/{customerId}/block")
    CreditStatementView block(@CurrentAdmin UserRole.AdminRole admin, @PathVariable UUID customerId,
            @RequestBody ReasonRequest request) {
        administration.block(customerId, admin.id(), request.reason());
        return statements.forCustomer(customerId, Currency.EUR);
    }

    @PostMapping("/{customerId}/unblock")
    CreditStatementView unblock(@CurrentAdmin UserRole.AdminRole admin, @PathVariable UUID customerId,
            @RequestBody ReasonRequest request) {
        administration.unblock(customerId, admin.id(), request.reason());
        return statements.forCustomer(customerId, Currency.EUR);
    }

    /** @param commandId the client's key for this button press — the same one on a retry, a new one on a new gift */
    record GoodwillRequest(@NotNull UUID commandId, @NotNull @Positive BigDecimal amount,
            @NotNull Currency currency, @NotBlank String reason) {
    }

    /** @param payoutRef how the money actually went back — a refund id, a transfer reference */
    record CashOutRequest(@NotBlank String payoutRef, String note) {
    }

    record ReasonRequest(@NotBlank String reason) {
    }

    record CashOutResponse(BigDecimal paid, String currency, CreditStatementView statement) {
    }
}
