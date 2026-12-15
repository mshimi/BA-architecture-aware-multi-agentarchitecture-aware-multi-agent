package com.example.demo.support.internal.infrastructure;

import com.example.demo.support.internal.domain.TicketAuditEntry;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Spring Data store for {@link TicketAuditEntry} — package-private. */
interface TicketAuditJpaRepository extends JpaRepository<TicketAuditEntry, UUID> {

    List<TicketAuditEntry> findByTicketIdOrderByCreatedAtDesc(UUID ticketId);
}
