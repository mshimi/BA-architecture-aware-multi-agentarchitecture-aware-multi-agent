package com.example.demo.support.internal.application;

import com.example.demo.shared.annotations.UseCase;
import com.example.demo.support.internal.domain.SupportException;
import com.example.demo.support.internal.domain.SupportTicket;
import com.example.demo.support.internal.domain.SupportTicketRepository;
import com.example.demo.support.internal.domain.TicketAuditEntry;
import com.example.demo.support.internal.domain.TicketAuditRepository;
import com.example.demo.support.internal.domain.TicketAuditType;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * An admin closes a ticket (terminal). Idempotent: closing an already-closed ticket is a no-op — no save, no audit
 * row, no event. On the effective close it raises {@code TicketClosed} and records a {@code CLOSED} audit entry.
 */
@UseCase
public class CloseTicketUseCase {

    private final SupportTicketRepository tickets;
    private final TicketAuditRepository audit;

    CloseTicketUseCase(SupportTicketRepository tickets, TicketAuditRepository audit) {
        this.tickets = tickets;
        this.audit = audit;
    }

    @Transactional
    public void execute(Command command) {
        SupportTicket ticket = tickets.findById(command.ticketId())
                .orElseThrow(() -> new SupportException.TicketNotFound(command.ticketId()));
        if (ticket.close(command.adminId())) {
            tickets.save(ticket);
            audit.save(TicketAuditEntry.record(ticket.id(), TicketAuditType.CLOSED, command.adminId(), null, null));
        }
    }

    public record Command(UUID ticketId, UUID adminId) {
    }
}
