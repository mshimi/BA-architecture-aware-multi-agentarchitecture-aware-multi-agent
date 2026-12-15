package com.example.demo.credit.internal.web.admin;

import com.example.demo.credit.internal.application.PayoutRequests;
import com.example.demo.credit.internal.domain.PayoutRequest;
import com.example.demo.security.CurrentAdmin;
import com.example.demo.security.UserRole;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * The operator's payout desk ({@code /api/admin/payout-requests}; ROLE_ADMIN via the global admin rule).
 * Approving requires the {@code payoutRef} of a payment refund that actually moved the money and agrees
 * with the request's amount — the record follows the money, never precedes it (422
 * {@code PAYOUT_NOT_VERIFIED} otherwise, same contract as the lot cash-out). Rejecting releases the hold.
 */
@RestController
@RequestMapping("/api/admin/payout-requests")
class PayoutRequestAdminController {

    private final PayoutRequests payouts;

    PayoutRequestAdminController(PayoutRequests payouts) {
        this.payouts = payouts;
    }

    /** {@code ?pending=true} = the inbox (oldest first); otherwise the whole history, newest first. */
    @GetMapping
    List<PayoutRequestAdminView> desk(@RequestParam(defaultValue = "false") boolean pending) {
        return payouts.desk(pending).stream().map(PayoutRequestAdminView::of).toList();
    }

    @PostMapping("/{id}/approve")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void approve(@PathVariable UUID id, @Valid @RequestBody ApproveBody body,
            @CurrentAdmin UserRole.AdminRole admin) {
        payouts.approve(id, body.payoutRef(), body.note(), admin.id());
    }

    @PostMapping("/{id}/reject")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void reject(@PathVariable UUID id, @Valid @RequestBody RejectBody body,
            @CurrentAdmin UserRole.AdminRole admin) {
        payouts.reject(id, body.note(), admin.id());
    }

    record ApproveBody(@NotBlank @Size(max = 120) String payoutRef, @Size(max = 500) String note) {
    }

    /** The reason is required on a rejection — a refused customer deserves a sentence, not a status. */
    record RejectBody(@NotBlank @Size(max = 500) String note) {
    }

    record PayoutRequestAdminView(UUID id, UUID customerId, BigDecimal amount,
            com.example.demo.shared.domain.money.Currency currency, String destination,
            PayoutRequest.Status status, String decisionNote, String payoutRef,
            Instant requestedAt, Instant decidedAt) {

        static PayoutRequestAdminView of(PayoutRequest request) {
            return new PayoutRequestAdminView(request.id(), request.customerId(),
                    request.amount().amount(), request.amount().currency(), request.destination(),
                    request.status(), request.decisionNote(), request.payoutRef(),
                    request.requestedAt(), request.decidedAt());
        }
    }
}
