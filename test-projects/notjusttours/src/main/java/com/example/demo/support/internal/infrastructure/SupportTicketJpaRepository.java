package com.example.demo.support.internal.infrastructure;

import com.example.demo.support.internal.domain.SupportTicket;
import com.example.demo.support.internal.domain.TicketStatus;
import com.example.demo.support.internal.domain.WaitingState;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Spring Data store for {@link SupportTicket} — package-private. */
interface SupportTicketJpaRepository extends JpaRepository<SupportTicket, UUID> {

    /** The user's ticket in the given status (used with {@code OPEN} — ≤1 by the partial index). Unlocked. */
    Optional<SupportTicket> findByUserIdAndStatus(UUID userId, TicketStatus status);

    /** As above but locked for update — the write path's singleton guard. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from SupportTicket t where t.userId = :userId and t.status = :status")
    Optional<SupportTicket> findByUserIdAndStatusLocked(@Param("userId") UUID userId,
            @Param("status") TicketStatus status);

    /** Every ticket the user ever opened, any status — the erasure listener's work list. */
    java.util.List<SupportTicket> findByUserId(UUID userId);

    /** Count of tickets in a status — the "open" figure for the admin inbox badge. */
    long countByStatus(TicketStatus status);

    /** Count of tickets in a status awaiting a given side — the "awaiting admin" figure for the badge. */
    long countByStatusAndWaitingState(TicketStatus status, WaitingState waitingState);

    /** The filtered inbox — a null filter means "any". Ordered newest-activity-first. */
    @Query("""
            select t from SupportTicket t
            where (:status is null or t.status = :status)
              and (:waiting is null or t.waitingState = :waiting)
              and (:assignee is null or t.assignedAdminId = :assignee)
            order by t.updatedAt desc""")
    Page<SupportTicket> inbox(@Param("status") TicketStatus status, @Param("waiting") WaitingState waiting,
            @Param("assignee") UUID assignee, Pageable pageable);
}
