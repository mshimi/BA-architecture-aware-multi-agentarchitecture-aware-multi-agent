package com.example.demo.support.internal.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * An image/PDF attached to a {@link TicketMessage}. The bytes live in the {@code media} module (referenced by
 * {@link #mediaId}); the filename / mime / size are duplicated here for cheap rendering without a media round-trip.
 * A bounded child of its message (≤3 per message), owned via the message's {@code @OneToMany}.
 */
@Entity
@Table(name = "support_ticket_message_attachments")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class MessageAttachment {

    @Id
    private UUID id;

    @Column(name = "media_id", nullable = false)
    private UUID mediaId;

    @Column(name = "filename", nullable = false)
    private String filename;

    @Column(name = "mime_type", nullable = false)
    private String mimeType;

    @Column(name = "size_bytes", nullable = false)
    private long sizeBytes;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    public MessageAttachment(UUID mediaId, String filename, String mimeType, long sizeBytes, int sortOrder) {
        this.id = UUID.randomUUID();
        this.mediaId = mediaId;
        this.filename = filename;
        this.mimeType = mimeType;
        this.sizeBytes = sizeBytes;
        this.sortOrder = sortOrder;
        this.createdAt = Instant.now();
    }

    public UUID id() {
        return id;
    }

    public UUID mediaId() {
        return mediaId;
    }

    public String filename() {
        return filename;
    }

    public String mimeType() {
        return mimeType;
    }

    public long sizeBytes() {
        return sizeBytes;
    }

    public int sortOrder() {
        return sortOrder;
    }

    /** Whether the attachment is an image (drives inline preview vs a file link in read models). */
    public boolean isImage() {
        return mimeType != null && mimeType.startsWith("image/");
    }
}
