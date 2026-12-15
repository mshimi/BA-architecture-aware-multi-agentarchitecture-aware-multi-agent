package com.example.demo.catalog.internal.domain.adminnotes;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * One admin-only document on an excursion — the official material from the supplier (description, price
 * list) as an image, PDF, Word or Excel file. The bytes live in the {@code media} module, PRIVATE to the
 * uploading admin — which {@code MediaContentResolver} serves to <em>any</em> admin and to nobody else.
 * filename/mime/size are denormalized here so the library renders without a media round-trip.
 *
 * <p>Deleting a document deletes its media too (the use case publishes
 * {@code MediaEvent.DeleteRequested.ById}). Excursions are never hard-deleted today; if that ever changes,
 * publish {@code MediaEvent.DeleteRequested.ByParent("excursion_admin_document", excursionId)} and bulk-drop
 * the rows alongside.
 */
@Entity
@Table(name = "excursion_admin_documents")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ExcursionAdminDocument {

    @Id
    @Column(name = "id")
    private UUID id;

    @Column(name = "excursion_id", nullable = false)
    private UUID excursionId;

    @Column(name = "media_id", nullable = false)
    private UUID mediaId;

    @Column(name = "filename", nullable = false)
    private String filename;

    @Column(name = "mime_type", nullable = false)
    private String mimeType;

    @Column(name = "size_bytes", nullable = false)
    private long sizeBytes;

    @Column(name = "uploaded_by_admin_id", nullable = false)
    private UUID uploadedByAdminId;

    @Column(name = "uploader_name", nullable = false)
    private String uploaderName;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    public static ExcursionAdminDocument of(UUID excursionId, UUID mediaId, String filename, String mimeType,
            long sizeBytes, UUID uploadedByAdminId, String uploaderName) {
        ExcursionAdminDocument document = new ExcursionAdminDocument();
        document.id = UUID.randomUUID();
        document.excursionId = excursionId;
        document.mediaId = mediaId;
        document.filename = filename;
        document.mimeType = mimeType;
        document.sizeBytes = sizeBytes;
        document.uploadedByAdminId = uploadedByAdminId;
        document.uploaderName = uploaderName;
        document.createdAt = Instant.now();
        return document;
    }

    public UUID id() {
        return id;
    }

    public UUID excursionId() {
        return excursionId;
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

    public UUID uploadedByAdminId() {
        return uploadedByAdminId;
    }

    public String uploaderName() {
        return uploaderName;
    }

    public Instant createdAt() {
        return createdAt;
    }

    /** Whether the file renders as a picture (drives the thumbnail-vs-icon choice in the admin UI). */
    public boolean isImage() {
        return mimeType != null && mimeType.startsWith("image/");
    }
}
