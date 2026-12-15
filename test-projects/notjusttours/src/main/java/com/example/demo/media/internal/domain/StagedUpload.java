package com.example.demo.media.internal.domain;

import com.example.demo.media.MediaPrivacy;
import com.example.demo.media.MediaType;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * Durable record of an upload that has been staged but not yet processed into a {@link Media} row. Together with
 * the bytes in {@link MediaStagingStore}, it is the crash-safe source the background processor (and the recovery
 * job) work from: until processing succeeds, both the bytes and this row survive, so the upload can always be
 * retried and is never silently lost.
 *
 * <p>The {@link #id() id} is the caller-supplied media id — the same id the owning aggregate (e.g. an excursion)
 * already references — so processing materialises exactly that {@link Media}.
 */
@Entity
@Table(name = "media_staging")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class StagedUpload {

    @Id
    private UUID id;

    @Column(name = "entity_type", nullable = false)
    private String entityType;

    @Column(name = "entity_id", nullable = false)
    private String entityId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private MediaType type;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private MediaPrivacy privacy;

    /** Owning user for private media; null for public. */
    @Column(name = "owner_user_id")
    private String ownerUserId;

    /** Where the bytes live in the staging store, plus their mime/size. */
    @Embedded
    private StoredFile staged;

    /**
     * Documents only: the name the file was uploaded under, carried through so the finished media downloads as
     * itself. Held here because a direct upload's request is long gone by the time it is completed.
     */
    @Column(name = "filename")
    private String filename;

    @Column(name = "staged_at", nullable = false)
    private Instant stagedAt;

    public static StagedUpload of(UUID mediaId, String entityType, String entityId, MediaType type,
                                  MediaPrivacy privacy, String ownerUserId, StoredFile staged) {
        return of(mediaId, entityType, entityId, type, privacy, ownerUserId, staged, null);
    }

    public static StagedUpload of(UUID mediaId, String entityType, String entityId, MediaType type,
                                  MediaPrivacy privacy, String ownerUserId, StoredFile staged, String filename) {
        StagedUpload upload = new StagedUpload();
        upload.id = Objects.requireNonNull(mediaId, "mediaId must not be null");
        upload.entityType = entityType;
        upload.entityId = entityId;
        upload.type = type;
        upload.privacy = privacy;
        upload.ownerUserId = ownerUserId;
        upload.staged = staged;
        upload.filename = filename;
        upload.stagedAt = Instant.now();
        return upload;
    }

    public UUID id() {
        return id;
    }

    public String entityType() {
        return entityType;
    }

    public String entityId() {
        return entityId;
    }

    public MediaType type() {
        return type;
    }

    public MediaPrivacy privacy() {
        return privacy;
    }

    public String ownerUserId() {
        return ownerUserId;
    }

    public StoredFile staged() {
        return staged;
    }

    /** Documents only: the name to give the finished media, or {@code null}. */
    public String filename() {
        return filename;
    }
}
