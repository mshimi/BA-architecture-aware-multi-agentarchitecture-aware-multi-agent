package com.example.demo.support.internal.infrastructure;

import com.example.demo.support.internal.domain.TicketMessage;
import com.example.demo.support.internal.domain.TicketMessageRepository;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Repository;

/** {@link TicketMessageRepository} over Spring Data JPA. */
@Repository
class TicketMessageRepositoryAdapter implements TicketMessageRepository {

    private final TicketMessageJpaRepository jpa;

    TicketMessageRepositoryAdapter(TicketMessageJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public TicketMessage save(TicketMessage message) {
        return jpa.save(message);
    }

    @Override
    public List<TicketMessage> findByTicket(UUID ticketId) {
        return jpa.findByTicketIdOrderByCreatedAtAsc(ticketId);
    }

    @Override
    public List<TicketMessage> findByTicketNewerThan(UUID ticketId, Instant since) {
        return jpa.findByTicketIdAndCreatedAtAfterOrderByCreatedAtAsc(ticketId, since);
    }

    @Override
    public Map<UUID, TicketMessage> latestConversationMessages(Collection<UUID> ticketIds) {
        if (ticketIds.isEmpty()) {
            return Map.of();
        }
        return jpa.findLatestConversationMessages(ticketIds).stream()
                // A rare exact-timestamp tie could yield two rows for a ticket; keep the last (stable).
                .collect(Collectors.toMap(TicketMessage::ticketId, Function.identity(), (a, b) -> b));
    }
}
