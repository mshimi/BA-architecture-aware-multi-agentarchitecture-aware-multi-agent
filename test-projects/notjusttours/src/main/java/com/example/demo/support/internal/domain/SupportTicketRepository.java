package com.example.demo.support.internal.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Persistence port for the {@link SupportTicket} aggregate. */
public interface SupportTicketRepository {

    SupportTicket save(SupportTicket ticket);

    /** The user's single open ticket, if any — unlocked (reads / the query side). */
    Optional<SupportTicket> findOpenForUser(UUID userId);

    /**
     * The user's single open ticket, if any, <strong>locked for update</strong> — the defence-in-depth guard (with
     * the partial unique index) for the one-open-ticket-per-user invariant during a post.
     */
    Optional<SupportTicket> lockOpenForUser(UUID userId);

    Optional<SupportTicket> findById(UUID ticketId);

    /** Every ticket the user ever opened, any status — the erasure listener's work list. */
    List<SupportTicket> findAllForUser(UUID userId);

    /**
     * The admin inbox — tickets matching the (nullable = "any") filters, newest activity first, one page. Returns a
     * Spring-free paged result the query layer maps to a view.
     */
    Page inbox(TicketStatus status, WaitingState waitingState, UUID assignedAdminId, int page, int size);

    /** Number of open tickets — the admin inbox badge's total. */
    long countOpen();

    /** Number of open tickets awaiting an admin reply — the admin inbox badge's "needs attention" count. */
    long countOpenAwaitingAdmin();

    /** A page of tickets plus the total matching count. */
    record Page(List<SupportTicket> rows, long total, int page, int size) {
    }
}
