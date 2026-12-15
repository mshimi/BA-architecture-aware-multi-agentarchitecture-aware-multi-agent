package com.example.demo.support.internal.application;

import com.example.demo.shared.annotations.UseCase;
import com.example.demo.support.internal.domain.TicketAuditType;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * Admin edits a ticket's subject (open only) — audited; a no-op when unchanged. Empty / over-long subjects are
 * rejected by the aggregate ({@code EmptyMessage} / {@code SubjectTooLong} → 400).
 */
@UseCase
public class SetTicketSubjectUseCase {

    private final MetadataEdit edit;

    SetTicketSubjectUseCase(MetadataEdit edit) {
        this.edit = edit;
    }

    @Transactional
    public void execute(Command command) {
        edit.apply(command.ticketId(), command.adminId(), TicketAuditType.SUBJECT_EDITED, true, ticket -> {
            String old = ticket.subject();
            String trimmed = command.subject() == null ? "" : command.subject().strip();
            if (trimmed.equals(old)) {
                return null;
            }
            ticket.setSubject(command.subject()); // aggregate trims + validates
            return new MetadataEdit.Result(old, ticket.subject());
        });
    }

    public record Command(UUID ticketId, UUID adminId, String subject) {
    }
}
