package com.example.demo.support.internal.queries;

import java.util.List;

/** Admin detail of a ticket: its header, the full thread (notes included) and the audit log (newest-first). */
public record TicketDetailView(TicketHeaderView header, List<MessageView> messages, List<AuditView> audit) {
}
