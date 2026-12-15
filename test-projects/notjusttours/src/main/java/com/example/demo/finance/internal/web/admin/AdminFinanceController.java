package com.example.demo.finance.internal.web.admin;

import com.example.demo.finance.internal.application.ManageSupplierAdjustments;
import com.example.demo.finance.internal.application.RecordPayout;
import com.example.demo.finance.internal.application.RecordSupplierPayment;
import com.example.demo.finance.internal.application.StartCostPayment;
import com.example.demo.finance.internal.domain.cost.CostStatus;
import com.example.demo.finance.internal.domain.revenue.RevenueStatus;
import com.example.demo.finance.internal.domain.supplier.AdjustmentStatus;
import com.example.demo.finance.internal.domain.supplier.ServiceType;
import com.example.demo.finance.internal.queries.CostDirectory;
import com.example.demo.finance.internal.queries.RevenueDirectory;
import com.example.demo.finance.internal.queries.SupplierAdjustmentDirectory;
import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.domain.money.Money;
import com.example.demo.security.CurrentAdmin;
import com.example.demo.security.UserRole;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * The accountant's revenue surface ({@code /api/admin/finance}; ROLE_ADMIN): the list of what sits at
 * Stripe, and the act of recording a manual transfer against the bookings it covered.
 *
 * <p>Recording is strict reconciliation — the entered amount must equal what the selected bookings should
 * bring, to the cent, or the request is refused with the expected figure. Stripe keeps no link between a
 * manual payout and its charges; the {@code Payout} recorded here is that link.
 */
@RestController
@RequestMapping("/api/admin/finance")
@Validated
class AdminFinanceController {

    private final RevenueDirectory directory;
    private final RecordPayout recordPayout;
    private final CostDirectory costDirectory;
    private final StartCostPayment startCostPayment;
    private final RecordSupplierPayment recordSupplierPayment;
    private final ManageSupplierAdjustments manageAdjustments;
    private final SupplierAdjustmentDirectory adjustmentDirectory;

    AdminFinanceController(RevenueDirectory directory, RecordPayout recordPayout,
            CostDirectory costDirectory, StartCostPayment startCostPayment,
            RecordSupplierPayment recordSupplierPayment, ManageSupplierAdjustments manageAdjustments,
            SupplierAdjustmentDirectory adjustmentDirectory) {
        this.directory = directory;
        this.recordPayout = recordPayout;
        this.costDirectory = costDirectory;
        this.startCostPayment = startCostPayment;
        this.recordSupplierPayment = recordSupplierPayment;
        this.manageAdjustments = manageAdjustments;
        this.adjustmentDirectory = adjustmentDirectory;
    }

    /** The working list — collectable by default, {@code ?status=COLLECTED} for what already landed. */
    @GetMapping("/revenues")
    List<RevenueDirectory.RevenueView> revenues(
            @RequestParam(defaultValue = "COLLECTABLE") RevenueStatus status) {
        return directory.byStatus(status);
    }

    /**
     * Record one received transfer: its external id as the bank shows it, the EUR amount that arrived, and
     * the bookings it covered. Answers with the payout and each booking's contribution, so the screen shows
     * what was actually reconciled.
     */
    @PostMapping("/payouts")
    RecordPayout.Result recordPayout(@CurrentAdmin UserRole.AdminRole admin,
            @RequestBody RecordPayoutRequest request) {
        return recordPayout.execute(new RecordPayout.Command(request.transactionId(), request.amountEur(),
                request.receivedAt(), request.bookingReferences(), admin.id()));
    }

    /**
     * @param transactionId the transfer as the outside world knows it — Stripe payout id or bank reference
     * @param amountEur     what actually arrived on the account, as the bank shows it
     * @param receivedAt    when the money landed
     */
    record RecordPayoutRequest(@NotBlank String transactionId, @NotNull @Positive BigDecimal amountEur,
            @NotNull Instant receivedAt, @NotEmpty List<@NotBlank String> bookingReferences) {
    }

    // ── the cost side ────────────────────────────────────────────────────────────────────────

    /** The supplier-money list — payable by default; narrow with {@code ?supplierId=} to build a batch. */
    @GetMapping("/costs")
    List<CostDirectory.CostView> costs(@RequestParam(defaultValue = "PAYABLE") CostStatus status,
            @RequestParam(required = false) java.util.UUID supplierId) {
        return costDirectory.byStatus(status, supplierId);
    }

    /**
     * Step one of paying a supplier: freeze every touched booking (refused unless CLOSED — permanently
     * blocked from here) and mark the costs as money-in-motion. One selection = one future transfer, so one
     * supplier, one currency.
     */
    @PostMapping("/costs/start-payment")
    List<StartCostPayment.CostView> startPayment(@CurrentAdmin UserRole.AdminRole admin,
            @RequestBody StartPaymentRequest request) {
        return startCostPayment.execute(request.costIds(), admin.id());
    }

    /**
     * Step two: the transfer was made — record it as the bank shows it. The supplier-currency amount must
     * equal the covered costs to the cent; the EUR amount is the real cost and is allocated per service.
     */
    @PostMapping("/supplier-payments")
    RecordSupplierPayment.Result recordSupplierPayment(@CurrentAdmin UserRole.AdminRole admin,
            @RequestBody SupplierPaymentRequest request) {
        return recordSupplierPayment.execute(new RecordSupplierPayment.Command(request.transactionId(),
                request.amount(), request.amountEur(), request.paidAt(), request.costIds(),
                request.adjustmentIds(), admin.id()));
    }

    record StartPaymentRequest(@NotEmpty List<java.util.UUID> costIds) {
    }

    /**
     * @param transactionId  the transfer as the bank shows it
     * @param amount         what was transferred, in the supplier's currency — checked against the costs
     *                       plus the selected adjustments, signed
     * @param amountEur      what actually left the EUR account — the real cost, recorded not computed
     * @param paidAt         when the money left
     * @param adjustmentIds  open entries of this supplier riding along — added or deducted; optional
     */
    record SupplierPaymentRequest(@NotBlank String transactionId, @NotNull @Positive BigDecimal amount,
            @NotNull @Positive BigDecimal amountEur, @NotNull Instant paidAt,
            @NotEmpty List<java.util.UUID> costIds, List<java.util.UUID> adjustmentIds) {
    }

    // ── the supplier's account ───────────────────────────────────────────────────────────────

    /** One supplier's signed entries — open by default: what the next payment batch can carry. */
    @GetMapping("/suppliers/{supplierId}/adjustments")
    List<SupplierAdjustmentDirectory.AdjustmentView> adjustments(@PathVariable java.util.UUID supplierId,
            @RequestParam(defaultValue = "OPEN") AdjustmentStatus status) {
        return adjustmentDirectory.bySupplier(supplierId, status);
    }

    /**
     * Enter one signed correction on the supplier's account — positive adds to their next payment,
     * negative deducts from it. For money that cannot land on the booking any more (BLOCKED); an open or
     * closed booking is corrected in fulfilment directly instead.
     */
    @PostMapping("/suppliers/{supplierId}/adjustments")
    List<SupplierAdjustmentDirectory.AdjustmentView> enterAdjustment(@CurrentAdmin UserRole.AdminRole admin,
            @org.springframework.web.bind.annotation.RequestHeader("Idempotency-Key") String idempotencyKey,
            @PathVariable java.util.UUID supplierId, @RequestBody AdjustmentRequest request) {
        manageAdjustments.enter(supplierId, Money.of(request.amount(), request.currency()), request.reason(),
                request.serviceId(), request.serviceType(), request.bookingReference(), admin.id(),
                idempotencyKey);
        return adjustmentDirectory.bySupplier(supplierId, AdjustmentStatus.OPEN);
    }

    /** Withdraw a wrongly entered entry — open only; a settled one moved money and stands forever. */
    @PostMapping("/suppliers/{supplierId}/adjustments/{adjustmentId}/cancel")
    List<SupplierAdjustmentDirectory.AdjustmentView> cancelAdjustment(@CurrentAdmin UserRole.AdminRole admin,
            @PathVariable java.util.UUID supplierId, @PathVariable java.util.UUID adjustmentId) {
        manageAdjustments.cancel(supplierId, adjustmentId, admin.id());
        return adjustmentDirectory.bySupplier(supplierId, AdjustmentStatus.OPEN);
    }

    /**
     * @param amount   signed, non-zero: positive = we owe the supplier more, negative = they owe us
     * @param reason   why the money moves — shown on the payment breakdown later, so write it for a reader
     */
    record AdjustmentRequest(@NotNull BigDecimal amount, @NotNull Currency currency,
            @NotBlank String reason, java.util.UUID serviceId, ServiceType serviceType,
            String bookingReference) {
    }
}
