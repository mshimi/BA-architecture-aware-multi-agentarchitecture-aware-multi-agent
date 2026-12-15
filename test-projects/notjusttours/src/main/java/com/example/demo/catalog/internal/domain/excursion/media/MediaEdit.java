package com.example.demo.catalog.internal.domain.excursion.media;

import java.util.UUID;

/**
 * A single change to an excursion's {@link Media} — assign / append / reorder / cover / remove an image or
 * video. Applied by {@link Media#apply}; the aggregate exposes one {@code updateMedia(MediaEdit)} entry point
 * and stays agnostic of the media mechanics. A removal reports its media id back so the aggregate can request
 * the underlying file's deletion.
 */
public sealed interface MediaEdit {

    /** Add an image to the gallery at an explicit priority. */
    record AssignImage(UUID mediaId, int priority) implements MediaEdit {}

    /** Append an image to the gallery at the next priority (end). */
    record AddImage(UUID mediaId) implements MediaEdit {}

    /** Change a gallery image's priority (its position in the gallery order). */
    record ReorderImage(UUID mediaId, int priority) implements MediaEdit {}

    /** Set the given image as the cover. */
    record AssignImageAsCover(UUID mediaId) implements MediaEdit {}

    /** Remove a gallery image (the aggregate requests deletion of the underlying file). */
    record UnassignImage(UUID mediaId) implements MediaEdit {}

    /** Add a video at an explicit priority. */
    record AssignVideo(UUID mediaId, int priority) implements MediaEdit {}

    /** Append a video at the next priority (end). */
    record AddVideo(UUID mediaId) implements MediaEdit {}

    /** Change a video's priority (its position in the video order). */
    record ReorderVideo(UUID mediaId, int priority) implements MediaEdit {}

    /** Remove a video (the aggregate requests deletion of the underlying file). */
    record UnassignVideo(UUID mediaId) implements MediaEdit {}
}