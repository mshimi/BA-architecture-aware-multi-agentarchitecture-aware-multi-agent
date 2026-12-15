package com.example.demo.admin.internal.application.auditlog;

import com.example.demo.admin.internal.domain.auditlog.AuditAction;
import com.example.demo.credit.CreditEvent;
import java.util.Map;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * The customer-money moves an operator authorises — goodwill, cash-outs, freezes and payout decisions.
 * The customer's own acts (asking for a payout, withdrawing the ask) are deliberately not here: the trail
 * records privilege, and asking for one's own money back is not a privilege.
 */
@Component
class CreditAuditListener {

    private static final String CUSTOMER = "CUSTOMER";

    private final RecordAuditEntryUseCase record;

    CreditAuditListener(RecordAuditEntryUseCase record) {
        this.record = record;
    }

    @ApplicationModuleListener
    void on(CreditEvent.CreditGranted event) {
        record.execute(AuditAction.CREDIT_GRANTED, event.grantedBy(), CUSTOMER,
                event.customerId().toString(),
                Map.of("amount", event.amount(), "reason", event.reason() == null ? "" : event.reason()),
                event.at());
    }

    @ApplicationModuleListener
    void on(CreditEvent.CreditCashedOut event) {
        record.execute(AuditAction.CREDIT_CASHED_OUT, event.by(), CUSTOMER,
                event.customerId().toString(),
                Map.of("lotId", event.lotId().toString(), "amount", event.amount(),
                        "payoutRef", event.payoutRef()),
                event.at());
    }

    @ApplicationModuleListener
    void on(CreditEvent.CreditAccountBlocked event) {
        record.execute(AuditAction.CREDIT_ACCOUNT_BLOCKED, event.by(), CUSTOMER,
                event.customerId().toString(),
                Map.of("reason", event.reason() == null ? "" : event.reason()),
                event.at());
    }

    @ApplicationModuleListener
    void on(CreditEvent.CreditAccountUnblocked event) {
        record.execute(AuditAction.CREDIT_ACCOUNT_UNBLOCKED, event.by(), CUSTOMER,
                event.customerId().toString(),
                Map.of("reason", event.reason() == null ? "" : event.reason()),
                event.at());
    }

    @ApplicationModuleListener
    void on(CreditEvent.PayoutRequestDecided event) {
        record.execute(AuditAction.PAYOUT_REQUEST_DECIDED, event.by(), "PAYOUT_REQUEST",
                event.requestId().toString(),
                Map.of("customerId", event.customerId().toString(),
                        "outcome", event.approved() ? "approved" : "rejected"),
                event.at());
    }
}
