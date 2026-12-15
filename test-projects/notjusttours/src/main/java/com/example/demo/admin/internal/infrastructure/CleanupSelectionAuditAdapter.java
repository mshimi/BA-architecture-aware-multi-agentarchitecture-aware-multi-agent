package com.example.demo.admin.internal.infrastructure;

import com.example.demo.admin.internal.application.auditlog.RecordAuditEntryUseCase;
import com.example.demo.admin.internal.domain.auditlog.AuditAction;
import com.example.demo.iam.CleanupSelectionAudit;
import com.example.demo.iam.CleanupAccountDeletionAudit;
import java.util.Map;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
@Transactional(propagation = Propagation.MANDATORY)
class CleanupSelectionAuditAdapter implements CleanupSelectionAudit, CleanupAccountDeletionAudit {

    private final RecordAuditEntryUseCase audit;

    CleanupSelectionAuditAdapter(RecordAuditEntryUseCase audit) {
        this.audit = audit;
    }

    @Override
    public void deleted(Deletion deletion) {
        audit.execute(AuditAction.UNVERIFIED_CUSTOMER_DELETED,
                deletion.actorId(), "CUSTOMER", deletion.accountId().toString(),
                Map.of("selectionId", deletion.selectionId().toString()), deletion.deletedAt());
    }

    @Override
    public void confirmed(Confirmation confirmation) {
        audit.execute(AuditAction.CUSTOMER_CLEANUP_CONFIRMED,
                confirmation.actorId(), "CUSTOMER_CLEANUP_SELECTION",
                confirmation.selectionId().toString(),
                Map.of(
                        "selectedCount", Long.toString(confirmation.selectedCount()),
                        "searchAsOf", confirmation.searchAsOf().toString(),
                        "createdWithinHours",
                        Integer.toString(confirmation.createdWithinHours()),
                        "minimumAgeHours",
                        Integer.toString(confirmation.minimumAgeHours())),
                confirmation.confirmedAt());
    }
}
