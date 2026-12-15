package com.example.demo.support.internal.queries;

import com.example.demo.support.internal.domain.MessageKind;
import com.example.demo.support.internal.domain.Subjects;
import com.example.demo.support.internal.domain.TicketMessage;
import java.time.Instant;

/**
 * The latest conversation message on a ticket, for the inbox preview — a short {@code excerpt}, whether it came
 * {@code fromAdmin} (a reply) or from the customer, and when. Notes are never surfaced here.
 */
public record LastMessageView(String excerpt, boolean fromAdmin, Instant createdAt) {

    static LastMessageView from(TicketMessage message) {
        MessageKind kind = message.kind();
        return new LastMessageView(Subjects.excerpt(message.body()), kind.fromAdmin(), message.createdAt());
    }
}
