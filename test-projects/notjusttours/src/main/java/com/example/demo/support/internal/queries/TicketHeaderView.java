package com.example.demo.support.internal.queries;

import com.example.demo.support.internal.domain.SupportTicket;
import com.example.demo.support.internal.domain.TicketCategory;
import com.example.demo.support.internal.domain.TicketPriority;
import com.example.demo.support.internal.domain.TicketStatus;
import com.example.demo.support.internal.domain.WaitingState;
import java.time.Instant;
import java.util.UUID;

/** Admin read view of a ticket's header — the inbox row and the top of the detail. */
public record TicketHeaderView(UUID id, UUID userId, String customerEmail, String customerName, TicketStatus status,
        WaitingState waitingState, TicketPriority priority, TicketCategory category, String subject, String bookingId,
        UUID assignedAdminId, Instant createdAt, Instant updatedAt, Instant closedAt) {

    static TicketHeaderView from(SupportTicket ticket) {
        return new TicketHeaderView(ticket.id(), ticket.userId(), ticket.customerEmail(), ticket.customerName(),
                ticket.status(), ticket.waitingState(), ticket.priority(), ticket.category(), ticket.subject(),
                ticket.bookingId(), ticket.assignedAdminId(), ticket.createdAt(), ticket.updatedAt(),
                ticket.closedAt());
    }
}
