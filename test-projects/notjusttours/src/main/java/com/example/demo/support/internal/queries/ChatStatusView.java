package com.example.demo.support.internal.queries;

import com.example.demo.support.internal.domain.TicketStatus;
import com.example.demo.support.internal.domain.WaitingState;

/**
 * A lean status of the customer's chat — enough for the storefront's "new reply" badge to poll cheaply without
 * pulling the whole thread. {@code waitingState == WAITING_CLIENT} on an open ticket means support has replied and
 * it is the customer's turn.
 */
public record ChatStatusView(boolean hasOpenTicket, TicketStatus status, WaitingState waitingState) {

    static ChatStatusView none() {
        return new ChatStatusView(false, null, null);
    }
}
