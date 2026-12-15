package com.example.demo.support.internal.domain;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Persistence port for {@link TicketMessage} (persisted independently of the ticket aggregate). */
public interface TicketMessageRepository {

    TicketMessage save(TicketMessage message);

    /** The full thread oldest-first (includes admin notes; callers filter for the customer view). */
    List<TicketMessage> findByTicket(UUID ticketId);

    /** Messages on a ticket created strictly after {@code since}, oldest-first — the customer poll. */
    List<TicketMessage> findByTicketNewerThan(UUID ticketId, Instant since);

    /**
     * The latest conversation message (a customer message or admin reply — <strong>not</strong> a private note) for
     * each of {@code ticketIds}, keyed by ticket id. The inbox preview; batch-loaded to avoid an N+1 over the page.
     */
    Map<UUID, TicketMessage> latestConversationMessages(Collection<UUID> ticketIds);
}
