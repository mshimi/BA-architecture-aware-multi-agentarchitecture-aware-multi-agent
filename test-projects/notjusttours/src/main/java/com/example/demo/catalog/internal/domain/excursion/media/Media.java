package com.example.demo.catalog.internal.domain.excursion.media;

import com.example.demo.catalog.internal.domain.excursion.ExcursionException;
import com.example.demo.catalog.internal.domain.excursion.publication.PublishReadiness;
import com.example.demo.catalog.internal.domain.excursion.publication.PublishReadinessChecker;
import com.example.demo.catalog.internal.domain.excursion.publication.PublishRequirement;
import jakarta.persistence.Embeddable;

import java.io.Serializable;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * Media references for an {@link Excursion}: the gallery images and videos — each a set of {@link MediaItem}s
 * (media id + priority) persisted as a single JSON(B) document and orderable by priority — plus the cover image
 * id, stored in its own column.
 *
 * <p>All are loose references to the {@code media} module; raw ids keep the modules decoupled. The JSON type
 * mappings live here; the <em>columns</em> (names) are declared by the embedding entity via
 * {@code @AttributeOverride}. All attributes are private with no accessors until something outside the
 * aggregate needs to read them.
 */
@Embeddable
public class Media implements Serializable, PublishReadiness {

    /**
     * Maximum number of gallery images an excursion may have.
     */
    public static final int MAX_IMAGES = 15;

    /**
     * Maximum number of videos an excursion may have.
     */
    public static final int MAX_VIDEOS = 3;

    /**
     * Gallery images (media id + priority), persisted as a single JSON(B) document.
     */
    @JdbcTypeCode(SqlTypes.JSON)
    private Set<MediaItem> images = new LinkedHashSet<>();

    /**
     * Videos (media id + priority), persisted as a single JSON(B) document.
     */
    @JdbcTypeCode(SqlTypes.JSON)
    private Set<MediaItem> videos = new LinkedHashSet<>();

    /**
     * The cover image id (a loose {@code media}-module ref); nullable.
     */
    private UUID coverImageId;

    protected Media() {
        // for JPA
    }

    public Media(Set<MediaItem> images, Set<MediaItem> videos, UUID coverImageId) {
        this.images = (images == null) ? new LinkedHashSet<>() : new LinkedHashSet<>(images);
        this.videos = (videos == null) ? new LinkedHashSet<>() : new LinkedHashSet<>(videos);
        this.coverImageId = coverImageId;
    }

    // ── Editing ────────────────────────────────────────────────────────────────────────────────────

    /**
     * Apply a single {@link MediaEdit} and return the media ids this excursion no longer references (empty unless
     * it was an unassign) — the aggregate turns those into file-deletion requests. All the gallery/video mechanics
     * and invariants live here; the aggregate just dispatches.
     *
     * <p><strong>"No longer references", not "was asked to remove"</strong> (D1). An id reported here has its
     * underlying file deleted, so reporting one the value object still points at leaves a live reference to a
     * deleted file. Unassigning therefore reports the id only once nothing in this VO — cover, gallery or videos —
     * still uses it.
     */
    public List<UUID> apply(MediaEdit edit) {
        return switch (edit) {
            case MediaEdit.AssignImage e -> { assignImage(e.mediaId(), e.priority()); yield List.of(); }
            case MediaEdit.AddImage e -> { assignImage(e.mediaId(), images.size()); yield List.of(); }
            case MediaEdit.ReorderImage e -> { reorderImage(e.mediaId(), e.priority()); yield List.of(); }
            case MediaEdit.AssignImageAsCover e -> { assignImageAsCover(e.mediaId()); yield List.of(); }
            case MediaEdit.UnassignImage e -> unassignImage(e.mediaId());
            case MediaEdit.AssignVideo e -> { assignVideo(e.mediaId(), e.priority()); yield List.of(); }
            case MediaEdit.AddVideo e -> { assignVideo(e.mediaId(), videos.size()); yield List.of(); }
            case MediaEdit.ReorderVideo e -> { reorderVideo(e.mediaId(), e.priority()); yield List.of(); }
            case MediaEdit.UnassignVideo e -> { unassignVideo(e.mediaId()); yield List.of(e.mediaId()); }
        };
    }

    // ── Images ─────────────────────────────────────────────────────────────────────────────────────

    /**
     * Add an image to the gallery.
     */
    private void assignImage(UUID mediaId, int priority) {
        if (containsMedia(images, mediaId)) {
            throw new ExcursionException.MediaRejected("Image " + mediaId + " is already assigned");
        }
        if (images.size() >= MAX_IMAGES) {
            throw new ExcursionException.MediaRejected("Cannot add more than " + MAX_IMAGES + " images to an excursion");
        }
        images.add(new MediaItem(mediaId, priority));
    }

    /**
     * Assign an image as the cover, upholding the ownership rule: <strong>an id is either the cover or a gallery
     * item, never both</strong> (D1).
     *
     * <p>The new cover is therefore taken out of the gallery, and the outgoing cover is demoted back into it. Both
     * matter: without the first, {@code AssignImage(A)} then {@code AssignImageAsCover(A)} left A in two places,
     * and unassigning it then deleted A's file while the gallery still showed it.
     *
     * <p>The demotion respects the gallery's capacity rather than bypassing it (D2). If the gallery is full the
     * outgoing cover is simply no longer referenced by this excursion — its file is <em>not</em> deleted, since
     * nothing reports it for deletion, so it remains recoverable. Rejecting the cover change instead would block a
     * routine admin action on any excursion with a full gallery.
     */
    private void assignImageAsCover(UUID mediaId) {
        if (mediaId == null) {
            throw new ExcursionException.MediaRejected("mediaId must not be null");
        }
        if (mediaId.equals(coverImageId)) {
            return; // already the cover — idempotent, and demoting it to itself would be nonsense
        }

        // The incoming cover leaves the gallery (a no-op when it came from outside it).
        images.removeIf(item -> item.mediaId().equals(mediaId));

        UUID outgoing = coverImageId;
        coverImageId = mediaId;

        // Appended at the end, not at priority 0: MediaItem equality is the (id, priority) pair, so a fixed 0
        // collided with whatever already held that position (D2).
        if (outgoing != null && !containsMedia(images, outgoing) && images.size() < MAX_IMAGES) {
            images.add(new MediaItem(outgoing, images.size()));
        }
    }

    /**
     * Remove an image, whether it is the cover, a gallery entry, or (on legacy data) both.
     *
     * @return the id to delete the file for, or empty when something in this VO still references it
     */
    private List<UUID> unassignImage(UUID mediaId) {
        boolean wasCover = coverImageId != null && coverImageId.equals(mediaId);
        boolean wasInGallery = images.removeIf(item -> item.mediaId().equals(mediaId));
        if (wasCover) {
            coverImageId = null;
        }
        if (!wasCover && !wasInGallery) {
            throw new ExcursionException.MediaRejected("Cannot unassign image that is not in the gallery");
        }
        // Clearing both places above means this is normally false. It is checked anyway because rows persisted
        // before the ownership rule existed can still hold the same id as cover *and* gallery item, and reporting
        // it would delete a file the gallery still points at.
        return stillReferenced(mediaId) ? List.of() : List.of(mediaId);
    }

    /** Whether anything in this value object — cover, gallery or videos — still points at {@code mediaId}. */
    private boolean stillReferenced(UUID mediaId) {
        return mediaId.equals(coverImageId) || containsMedia(images, mediaId) || containsMedia(videos, mediaId);
    }

    /**
     * Change an image's priority (its position in the gallery order).
     */
    private void reorderImage(UUID mediaId, int priority) {
        if (!images.removeIf(item -> item.mediaId().equals(mediaId))) {
            throw new ExcursionException.MediaRejected("Cannot reorder image that is not in the gallery");
        }
        images.add(new MediaItem(mediaId, priority));
    }

    // ── Videos ─────────────────────────────────────────────────────────────────────────────────────

    /**
     * Add a video.
     */
    private void assignVideo(UUID mediaId, int priority) {
        if (containsMedia(videos, mediaId)) {
            throw new ExcursionException.MediaRejected("Video " + mediaId + " is already assigned");
        }
        if (videos.size() >= MAX_VIDEOS) {
            throw new ExcursionException.MediaRejected("Cannot add more than " + MAX_VIDEOS + " videos to an excursion");
        }
        videos.add(new MediaItem(mediaId, priority));
    }

    /**
     * Remove a video.
     */
    private void unassignVideo(UUID mediaId) {
        if (!videos.removeIf(item -> item.mediaId().equals(mediaId))) {
            throw new ExcursionException.MediaRejected("Cannot delete video that is not in the list");
        }
    }

    /**
     * Change a video's priority (its position in the video order).
     */
    private void reorderVideo(UUID mediaId, int priority) {
        if (!videos.removeIf(item -> item.mediaId().equals(mediaId))) {
            throw new ExcursionException.MediaRejected("Cannot reorder video that is not in the list");
        }
        videos.add(new MediaItem(mediaId, priority));
    }

    private static boolean containsMedia(Set<MediaItem> items, UUID mediaId) {
        return items.stream().anyMatch(item -> item.mediaId().equals(mediaId));
    }

    // ── Publication readiness ────────────────────────────────────────────────────────────────────────

    /**
     * Report the media requirements that are not yet met: a cover image must be set, and the gallery must hold at
     * least {@link PublishReadinessChecker#minGalleryImages()} images.
     */
    @Override
    public void checkReadiness(PublishReadinessChecker checker) {
        checker.require(coverImageId != null, PublishRequirement.COVER_IMAGE);
        checker.require(images.size() >= checker.minGalleryImages(), PublishRequirement.GALLERY_IMAGES);
    }

    // ── Read accessors (package-private; the aggregate projects these into the read view) ────────────

    Set<MediaItem> images() {
        return images;
    }

    Set<MediaItem> videos() {
        return videos;
    }

    UUID coverImageId() {
        return coverImageId;
    }
}