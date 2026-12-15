package com.example.demo.support.internal.application;

import com.example.demo.shared.annotations.UseCase;
import com.example.demo.support.internal.domain.TicketAuditType;
import com.example.demo.support.internal.domain.WaitingState;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * Admin sets whose turn it is on a ticket from the inbox (open only). <strong>Not audited</strong> — it changes too
 * often to log usefully; a no-op when unchanged.
 */
@UseCase
public class SetTicketWaitingStateUseCase {

    private final MetadataEdit edit;

    SetTicketWaitingStateUseCase(MetadataEdit edit) {
        this.edit = edit;
    }

    @Transactional
    public void execute(Command command) {
        edit.apply(command.ticketId(), command.adminId(), TicketAuditType.ASSIGNED /* unused: not audited */, false,
                ticket -> {
                    WaitingState old = ticket.waitingState();
                    if (old == command.waitingState()) {
                        return null;
                    }
                    ticket.setWaitingState(command.waitingState());
                    return new MetadataEdit.Result(old.name(), command.waitingState().name());
                });
    }

    public record Command(UUID ticketId, UUID adminId, WaitingState waitingState) {
    }
}
