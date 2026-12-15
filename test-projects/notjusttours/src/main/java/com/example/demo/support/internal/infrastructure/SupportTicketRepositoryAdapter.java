package com.example.demo.support.internal.infrastructure;

import com.example.demo.support.internal.domain.SupportTicket;
import com.example.demo.support.internal.domain.SupportTicketRepository;
import com.example.demo.support.internal.domain.TicketStatus;
import com.example.demo.support.internal.domain.WaitingState;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Repository;
import com.example.demo.shared.web.PageClamp;

/** {@link SupportTicketRepository} over Spring Data JPA. */
@Repository
class SupportTicketRepositoryAdapter implements SupportTicketRepository {

    private final SupportTicketJpaRepository jpa;

    SupportTicketRepositoryAdapter(SupportTicketJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public SupportTicket save(SupportTicket ticket) {
        return jpa.save(ticket);
    }

    @Override
    public Optional<SupportTicket> findOpenForUser(UUID userId) {
        return jpa.findByUserIdAndStatus(userId, TicketStatus.OPEN);
    }

    @Override
    public Optional<SupportTicket> lockOpenForUser(UUID userId) {
        return jpa.findByUserIdAndStatusLocked(userId, TicketStatus.OPEN);
    }

    @Override
    public Optional<SupportTicket> findById(UUID ticketId) {
        return jpa.findById(ticketId);
    }

    @Override
    public java.util.List<SupportTicket> findAllForUser(UUID userId) {
        return jpa.findByUserId(userId);
    }

    @Override
    public Page inbox(TicketStatus status, WaitingState waitingState, UUID assignedAdminId, int page, int size) {
        var result = jpa.inbox(status, waitingState, assignedAdminId, PageRequest.of(PageClamp.page(page), PageClamp.size(size)));
        return new Page(result.getContent(), result.getTotalElements(), page, size);
    }

    @Override
    public long countOpen() {
        return jpa.countByStatus(TicketStatus.OPEN);
    }

    @Override
    public long countOpenAwaitingAdmin() {
        return jpa.countByStatusAndWaitingState(TicketStatus.OPEN, WaitingState.WAITING_ADMIN);
    }
}
