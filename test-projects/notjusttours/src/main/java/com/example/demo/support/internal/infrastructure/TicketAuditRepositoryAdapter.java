package com.example.demo.support.internal.infrastructure;

import com.example.demo.support.internal.domain.TicketAuditEntry;
import com.example.demo.support.internal.domain.TicketAuditRepository;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Repository;

/** {@link TicketAuditRepository} over Spring Data JPA. */
@Repository
class TicketAuditRepositoryAdapter implements TicketAuditRepository {

    private final TicketAuditJpaRepository jpa;

    TicketAuditRepositoryAdapter(TicketAuditJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public TicketAuditEntry save(TicketAuditEntry entry) {
        return jpa.save(entry);
    }

    @Override
    public List<TicketAuditEntry> findByTicket(UUID ticketId) {
        return jpa.findByTicketIdOrderByCreatedAtDesc(ticketId);
    }
}
