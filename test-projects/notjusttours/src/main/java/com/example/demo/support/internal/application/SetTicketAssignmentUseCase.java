package com.example.demo.support.internal.application;

import com.example.demo.shared.annotations.UseCase;
import com.example.demo.support.internal.domain.TicketAuditType;
import java.util.Objects;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/** Admin assigns or unassigns a ticket (open only) — audited; a no-op when unchanged. */
@UseCase
public class SetTicketAssignmentUseCase {

    private final MetadataEdit edit;

    SetTicketAssignmentUseCase(MetadataEdit edit) {
        this.edit = edit;
    }

    @Transactional
    public void execute(Command command) {
        edit.apply(command.ticketId(), command.adminId(), TicketAuditType.ASSIGNED, true, ticket -> {
            UUID old = ticket.assignedAdminId();
            if (Objects.equals(old, command.assignedAdminId())) {
                return null;
            }
            ticket.setAssignment(command.assignedAdminId());
            return new MetadataEdit.Result(str(old), str(command.assignedAdminId()));
        });
    }

    private static String str(UUID value) {
        return value == null ? null : value.toString();
    }

    /** {@code assignedAdminId} null unassigns. */
    public record Command(UUID ticketId, UUID adminId, UUID assignedAdminId) {
    }
}
