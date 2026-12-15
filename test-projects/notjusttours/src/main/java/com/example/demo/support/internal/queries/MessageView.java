package com.example.demo.support.internal.queries;

import com.example.demo.support.internal.domain.MessageKind;
import com.example.demo.support.internal.domain.TicketMessage;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Read view of one message. {@code fromAdmin} drives bubble alignment; {@code isNote} marks an admin-only private
 * note (present only in the admin detail — the customer view never includes notes).
 */
public record MessageView(UUID id, MessageKind kind, boolean fromAdmin, boolean isNote, String body,
        Instant createdAt, List<AttachmentView> attachments) {

    static MessageView from(TicketMessage message) {
        return new MessageView(
                message.id(),
                message.kind(),
                message.kind().fromAdmin(),
                message.kind().isNote(),
                message.body(),
                message.createdAt(),
                message.attachments().stream().map(AttachmentView::from).toList());
    }
}
