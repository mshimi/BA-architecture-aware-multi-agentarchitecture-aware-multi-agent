package com.example.demo.support.internal.domain;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import org.hibernate.annotations.BatchSize;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * One message in a ticket's thread — persisted independently of the {@link SupportTicket} aggregate (the thread is
 * high-volume and read via queries, not held on the aggregate). Its {@link MessageKind} decides visibility. Carries
 * its (≤3) {@link MessageAttachment}s as a bounded owned collection (eager — always shown with the message).
 */
@Entity
@Table(name = "support_ticket_messages", indexes = {
        @Index(name = "idx_support_messages_ticket", columnList = "ticket_id, created_at")})
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class TicketMessage {

    @Id
    private UUID id;

    @Column(name = "ticket_id", nullable = false)
    private UUID ticketId;

    @Column(name = "author_user_id", nullable = false)
    private UUID authorUserId;

    @Enumerated(EnumType.STRING)
    @Column(name = "kind", nullable = false)
    private MessageKind kind;

    /**
     * The message text. {@code text}, not the default {@code varchar(255)}: a support message describing a booking
     * problem routinely runs longer, and the truncation showed up as an unhandled 500 at flush with the message
     * lost. The length ceiling that does exist is enforced in the application layer
     * ({@code AttachmentIngest.MAX_BODY_LENGTH}), so an oversized body is a clean 400 rather than a database error.
     */
    @Column(name = "body", nullable = false, columnDefinition = "text")
    private String body;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    // LAZY (book audit tier 2 #4 / support Q1): every reader is @Transactional(readOnly), so thread views
    // load attachments on access — batched below — while the admin inbox previews, which never render
    // attachments, stop loading them at all (they used to pay one wasted SELECT per previewed message).
    @BatchSize(size = 50)
    @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    @JoinColumn(name = "message_id", nullable = false)
    @OrderBy("sortOrder ASC")
    private List<MessageAttachment> attachments = new ArrayList<>();

    private TicketMessage(UUID ticketId, UUID authorUserId, MessageKind kind, String body) {
        this.id = UUID.randomUUID();
        this.ticketId = ticketId;
        this.authorUserId = authorUserId;
        this.kind = kind;
        this.body = body == null ? "" : body;
        this.createdAt = Instant.now();
    }

    /** A new message on {@code ticketId} from {@code authorUserId} of the given {@code kind}. */
    public static TicketMessage of(UUID ticketId, UUID authorUserId, MessageKind kind, String body) {
        return new TicketMessage(ticketId, authorUserId, kind, body);
    }

    /** Attach an already-uploaded media reference (called by the attachment ingest, in message order). */
    public void attach(MessageAttachment attachment) {
        this.attachments.add(attachment);
    }

    public UUID id() {
        return id;
    }

    public UUID ticketId() {
        return ticketId;
    }

    public UUID authorUserId() {
        return authorUserId;
    }

    public MessageKind kind() {
        return kind;
    }

    public String body() {
        return body;
    }

    public Instant createdAt() {
        return createdAt;
    }

    public List<MessageAttachment> attachments() {
        return List.copyOf(attachments);
    }
}
