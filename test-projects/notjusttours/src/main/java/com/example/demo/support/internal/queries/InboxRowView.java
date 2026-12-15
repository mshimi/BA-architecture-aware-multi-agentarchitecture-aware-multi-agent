package com.example.demo.support.internal.queries;

/**
 * One row of the admin inbox — the ticket {@link TicketHeaderView header} plus its {@link LastMessageView latest
 * message} preview ({@code null} only if a ticket somehow has no conversation message yet).
 */
public record InboxRowView(TicketHeaderView header, LastMessageView lastMessage) {
}
