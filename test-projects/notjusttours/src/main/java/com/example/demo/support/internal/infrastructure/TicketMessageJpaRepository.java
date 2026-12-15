package com.example.demo.support.internal.infrastructure;

import com.example.demo.support.internal.domain.TicketMessage;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Spring Data store for {@link TicketMessage} — package-private. */
interface TicketMessageJpaRepository extends JpaRepository<TicketMessage, UUID> {

    List<TicketMessage> findByTicketIdOrderByCreatedAtAsc(UUID ticketId);

    List<TicketMessage> findByTicketIdAndCreatedAtAfterOrderByCreatedAtAsc(UUID ticketId, Instant since);

    /** The latest non-note message per ticket (greatest-created-at-per-ticket) for the given tickets. */
    @Query("""
            select m from TicketMessage m
            where m.ticketId in :ticketIds
              and m.kind <> com.example.demo.support.internal.domain.MessageKind.ADMIN_NOTE
              and m.createdAt = (
                select max(m2.createdAt) from TicketMessage m2
                where m2.ticketId = m.ticketId
                  and m2.kind <> com.example.demo.support.internal.domain.MessageKind.ADMIN_NOTE)""")
    List<TicketMessage> findLatestConversationMessages(@Param("ticketIds") Collection<UUID> ticketIds);
}
