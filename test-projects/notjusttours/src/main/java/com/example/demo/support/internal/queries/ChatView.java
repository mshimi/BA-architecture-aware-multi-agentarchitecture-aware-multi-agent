package com.example.demo.support.internal.queries;

import com.example.demo.support.internal.domain.TicketStatus;
import com.example.demo.support.internal.domain.WaitingState;
import java.util.List;
import java.util.UUID;

/**
 * The customer's chat surface. When the customer has no open conversation, {@code hasOpenTicket} is false and the
 * rest is null/empty (the client shows an empty composer). Otherwise it carries the open ticket's thread
 * (oldest-first, <strong>notes excluded</strong>) and whose turn it is.
 */
public record ChatView(boolean hasOpenTicket, UUID ticketId, TicketStatus status, WaitingState waitingState,
        List<MessageView> messages) {

    static ChatView none() {
        return new ChatView(false, null, null, null, List.of());
    }

    static ChatView of(UUID ticketId, TicketStatus status, WaitingState waitingState, List<MessageView> messages) {
        return new ChatView(true, ticketId, status, waitingState, messages);
    }
}
