package com.example.demo.support.internal.application;

import com.example.demo.support.internal.domain.SupportException;
import com.example.demo.support.internal.domain.SupportTicket;
import com.example.demo.support.internal.domain.SupportTicketRepository;
import com.example.demo.support.internal.domain.TicketAuditEntry;
import com.example.demo.support.internal.domain.TicketAuditRepository;
import com.example.demo.support.internal.domain.TicketAuditType;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Shared orchestration for the admin metadata edits: load the (open) ticket, run the change, and — only if it
 * actually changed — save and (when audited) append the before/after audit entry. Each metadata use case supplies the
 * {@link Change}: it captures the old value, mutates the aggregate, and returns the {@link Result}, or {@code null}
 * to signal a no-op (unchanged) so nothing is written and the audit log stays quiet.
 */
@Component
class MetadataEdit {

    private final SupportTicketRepository tickets;
    private final TicketAuditRepository audit;

    MetadataEdit(SupportTicketRepository tickets, TicketAuditRepository audit) {
        this.tickets = tickets;
        this.audit = audit;
    }

    void apply(UUID ticketId, UUID adminId, TicketAuditType type, boolean audited, Change change) {
        SupportTicket ticket = tickets.findById(ticketId)
                .orElseThrow(() -> new SupportException.TicketNotFound(ticketId));
        ticket.requireOpen();
        Result result = change.apply(ticket);
        if (result == null) {
            return; // unchanged — no save, no audit
        }
        tickets.save(ticket);
        if (audited) {
            audit.save(TicketAuditEntry.record(ticketId, type, adminId, result.from(), result.to()));
        }
    }

    /** A metadata change: mutate the ticket and return the before/after (or null for a no-op). */
    @FunctionalInterface
    interface Change {
        Result apply(SupportTicket ticket);
    }

    /** The before/after values for the audit row. */
    record Result(String from, String to) {
    }
}
