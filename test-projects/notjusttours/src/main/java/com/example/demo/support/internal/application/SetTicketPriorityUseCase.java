package com.example.demo.support.internal.application;

import com.example.demo.shared.annotations.UseCase;
import com.example.demo.support.internal.domain.TicketAuditType;
import com.example.demo.support.internal.domain.TicketPriority;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/** Admin sets a ticket's priority (open only) — audited; a no-op when unchanged. */
@UseCase
public class SetTicketPriorityUseCase {

    private final MetadataEdit edit;

    SetTicketPriorityUseCase(MetadataEdit edit) {
        this.edit = edit;
    }

    @Transactional
    public void execute(Command command) {
        edit.apply(command.ticketId(), command.adminId(), TicketAuditType.PRIORITY_CHANGED, true, ticket -> {
            TicketPriority old = ticket.priority();
            if (old == command.priority()) {
                return null;
            }
            ticket.setPriority(command.priority());
            return new MetadataEdit.Result(old.name(), command.priority().name());
        });
    }

    public record Command(UUID ticketId, UUID adminId, TicketPriority priority) {
    }
}
