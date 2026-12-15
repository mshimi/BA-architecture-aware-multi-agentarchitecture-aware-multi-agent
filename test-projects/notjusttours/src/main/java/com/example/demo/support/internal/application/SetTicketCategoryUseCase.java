package com.example.demo.support.internal.application;

import com.example.demo.shared.annotations.UseCase;
import com.example.demo.support.internal.domain.TicketAuditType;
import com.example.demo.support.internal.domain.TicketCategory;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/** Admin re-categorises a ticket (open only) — audited; a no-op when unchanged. */
@UseCase
public class SetTicketCategoryUseCase {

    private final MetadataEdit edit;

    SetTicketCategoryUseCase(MetadataEdit edit) {
        this.edit = edit;
    }

    @Transactional
    public void execute(Command command) {
        edit.apply(command.ticketId(), command.adminId(), TicketAuditType.CATEGORY_CHANGED, true, ticket -> {
            TicketCategory old = ticket.category();
            if (old == command.category()) {
                return null;
            }
            ticket.setCategory(command.category());
            return new MetadataEdit.Result(old.name(), command.category().name());
        });
    }

    public record Command(UUID ticketId, UUID adminId, TicketCategory category) {
    }
}
