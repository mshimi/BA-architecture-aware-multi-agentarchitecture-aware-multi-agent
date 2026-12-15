package com.example.demo.support.internal.domain;

import java.util.List;
import java.util.UUID;

/** Persistence port for the {@link TicketAuditEntry} log. */
public interface TicketAuditRepository {

    TicketAuditEntry save(TicketAuditEntry entry);

    /** A ticket's audit entries, newest-first (the admin timeline). */
    List<TicketAuditEntry> findByTicket(UUID ticketId);
}
