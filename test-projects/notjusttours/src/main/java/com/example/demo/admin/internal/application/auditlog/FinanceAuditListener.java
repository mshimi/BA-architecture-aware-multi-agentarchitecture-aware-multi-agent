package com.example.demo.admin.internal.application.auditlog;

import com.example.demo.admin.internal.domain.auditlog.AuditAction;
import com.example.demo.finance.FinanceEvent;
import java.util.Map;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * The money moves an operator authorises — the design note's second named source, listening to the event
 * family finance publishes for exactly this trail (the actor always reached finance's own rows; the events
 * are how it finally leaves the module).
 */
@Component
class FinanceAuditListener {

    private final RecordAuditEntryUseCase record;

    FinanceAuditListener(RecordAuditEntryUseCase record) {
        this.record = record;
    }

    @ApplicationModuleListener
    void on(FinanceEvent.PayoutRecorded event) {
        record.execute(AuditAction.PAYOUT_RECORDED, event.recordedBy(), "PAYOUT",
                event.payoutId().toString(),
                Map.of("transactionId", event.transactionId(), "amountEur", event.amountEur()),
                event.at());
    }

    @ApplicationModuleListener
    void on(FinanceEvent.SupplierPaymentRecorded event) {
        record.execute(AuditAction.SUPPLIER_PAYMENT_RECORDED, event.recordedBy(), "SUPPLIER_PAYMENT",
                event.paymentId().toString(),
                Map.of("transactionId", event.transactionId(), "amountEur", event.amountEur()),
                event.at());
    }

    @ApplicationModuleListener
    void on(FinanceEvent.AdjustmentEntered event) {
        record.execute(AuditAction.ADJUSTMENT_ENTERED, event.createdBy(), "ADJUSTMENT",
                event.adjustmentId().toString(),
                Map.of("supplierId", event.supplierId().toString(), "amount", event.amount(),
                        "reason", event.reason() == null ? "" : event.reason()),
                event.at());
    }

    @ApplicationModuleListener
    void on(FinanceEvent.AdjustmentCancelled event) {
        record.execute(AuditAction.ADJUSTMENT_CANCELLED, event.by(), "ADJUSTMENT",
                event.adjustmentId().toString(),
                Map.of("supplierId", event.supplierId().toString()),
                event.at());
    }
}
