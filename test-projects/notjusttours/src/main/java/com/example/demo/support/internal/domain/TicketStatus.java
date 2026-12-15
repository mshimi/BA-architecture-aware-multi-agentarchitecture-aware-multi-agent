package com.example.demo.support.internal.domain;

/** Ticket lifecycle. Closure is terminal — there is no reopen; a post after close opens a fresh ticket. */
public enum TicketStatus {
    OPEN,
    CLOSED
}
