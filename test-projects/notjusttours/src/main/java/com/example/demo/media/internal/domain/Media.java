package com.example.demo.media.internal.domain;

import com.example.demo.media.MediaEvent;
import com.example.demo.media.MediaType;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.BatchSize;
import org.springframework.data.domain.AbstractAggregateRoot;

/**
 * Aggregate root for an uploaded media item, of any {@link MediaType}. Holds the original bytes and,
 * depending on its type, owns its derived image {@link Rendition} sizes (images) or references a
 * separate poster image (videos). Renditions are reached only through this root and share its
 * lifecycle.
 *
 * <p>Type-specific operations are guarded: {@link #addRendition} only applies to images,
 * {@link #attachPoster} only to videos. Create one with {@link #of}, which takes the id the caller has already
 * keyed its objects under.
 */
@Entity
@Table(name = "media", indexes = {
        // Lookups by owning entity (findByOwner_EntityType…/findByOwner_EntityId) and by owning user.
        @Index(name = "idx_media_owner", columnList = "entity_type, entity_id"),
        @Index(name = "idx_media_owner_user", columnList = "owner_user_id")
})
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Media extends AbstractAggregateRoot<Media> {

    /**
     * {@link MediaOwner#entityType()} of the still-frame poster image a video owns. The auto-generated (or
     * admin-supplied) cover is a normal image {@code Media} owned by its video under this type + the video id,
     * so it participates in rendition generation and is cascade-deleted with the video.
     */
    public static final String POSTER_OWNER_TYPE = "video_poster";

    @Id
    private UUID id;

    @Enumerated(EnumType.STRING)
    private MediaType type;

    @Embedded
    private MediaOwner owner;

    /** The originally uploaded bytes — the archival source any renditions are derived from. */
    @Embedded
    private StoredFile original;

    /** Privacy + (for private media) the owning user. */
    @Embedded
    private MediaAccess access;

    private Instant createdAt;

    /** Videos only: the still-frame poster {@code Media} (a separate aggregate), by id. */
    @Column(name = "poster_image_id")
    private UUID posterImageId;

    /**
     * Documents only: the name a browser should save this as, or {@code null} to display it in place.
     *
     * <p>On the aggregate rather than on {@link StoredFile}, which is embedded in renditions too — a derived
     * thumbnail has no business carrying a download name.
     */
    @Column(name = "download_filename")
    private String downloadFilename;

    /** Images only: derived web sizes (thumbnail / medium / large). */
    @ElementCollection
    @CollectionTable(name = "media_rendition", joinColumns = @JoinColumn(name = "media_id"))
    @BatchSize(size = 50)
    private List<Rendition> renditions = new ArrayList<>();

    private Media(UUID id, MediaType type, MediaOwner owner, StoredFile original, MediaAccess access) {
        this.id = id;
        this.type = type;
        this.owner = owner;
        this.original = original;
        this.access = access;
        this.createdAt = Instant.now();
        registerEvent(new MediaEvent.Created(id.toString(), owner.entityType(), owner.entityId()));
    }

    /**
     * Create a media of the given type under a <em>caller-supplied</em> id.
     *
     * <p>The id is always the caller's, deliberately: an object's storage key is derived from it
     * ({@link MediaObjectRef}), so the id has to be settled before the bytes are written. There is no
     * id-generating factory, because one would let a caller store bytes under one id and create the row under
     * another — leaving the media pointing at nothing and orphaning the objects.
     */
    public static Media of(UUID id, MediaType type, MediaOwner owner, StoredFile original, MediaAccess access) {
        return new Media(id, type, owner, original, access);
    }

    /**
     * Adds a derived size rendition.
     *
     * @throws IllegalStateException if this media is not an image
     */
    public void addRendition(Rendition rendition) {
        if (type != MediaType.IMAGE) {
            throw new IllegalStateException("Only images carry renditions, not " + type);
        }
        if (rendition == null) {
            throw new IllegalArgumentException("rendition must not be null");
        }
        renditions.add(rendition);
    }

    /**
     * Links the still-frame poster image (a separate {@code Media}) by id.
     *
     * @throws IllegalStateException if this media is not a video
     */
    public void attachPoster(UUID imageId) {
        if (type != MediaType.VIDEO) {
            throw new IllegalStateException("Only videos have a poster, not " + type);
        }
        if (imageId == null) {
            throw new IllegalArgumentException("poster image id must not be null");
        }
        this.posterImageId = imageId;
    }

    /**
     * Records the name this should be saved as when downloaded.
     *
     * <p>Documents only: images and video are meant to render in place, and giving them a download name would
     * invite a browser to save what the page wanted to display.
     *
     * @throws IllegalStateException if this media is not a file
     */
    public void nameForDownload(String filename) {
        if (type != MediaType.FILE) {
            throw new IllegalStateException("Only files carry a download name, not " + type);
        }
        this.downloadFilename = filename;
    }

    /**
     * Registers the {@link MediaEvent.Deleted} event. Call before deleting the row through the
     * repository — Spring Data publishes the aggregate's events on delete.
     */
    public void markDeleted() {
        registerEvent(new MediaEvent.Deleted(id.toString(), owner.entityType(), owner.entityId()));
    }

    public UUID id() {
        return id;
    }

    public MediaType type() {
        return type;
    }

    /** Videos only: the linked poster image's id, or {@code null} until the cover has been generated/attached. */
    public UUID posterImageId() {
        return posterImageId;
    }

    public StoredFile original() {
        return original;
    }

    public MediaAccess access() {
        return access;
    }

    /** Documents only: the name to save this as, or {@code null} to display it in place. */
    public String downloadFilename() {
        return downloadFilename;
    }

    public List<Rendition> renditions() {
        return Collections.unmodifiableList(renditions);
    }
}