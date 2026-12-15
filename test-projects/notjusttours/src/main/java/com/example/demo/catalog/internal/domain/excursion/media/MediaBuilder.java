package com.example.demo.catalog.internal.domain.excursion.media;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Fluent builder for {@link Media}: collect gallery images and videos (each a {@link MediaItem} — media id +
 * priority) plus an optional cover image, then {@link #build()} the value object. A convenience for assembling
 * a {@code Media} up front (e.g. at excursion creation); ongoing edits go through {@link Media#apply(MediaEdit)}.
 */
public class MediaBuilder {

    private final Set<MediaItem> images = new LinkedHashSet<>();
    private final Set<MediaItem> videos = new LinkedHashSet<>();
    private UUID coverImageId;

    /** Add a gallery image at the given priority (its position in the gallery order). */
    public MediaBuilder image(UUID mediaId, int priority) {
        images.add(new MediaItem(mediaId, priority));
        return this;
    }

    /** Add a video at the given priority (its position in the video order). */
    public MediaBuilder video(UUID mediaId, int priority) {
        videos.add(new MediaItem(mediaId, priority));
        return this;
    }

    /** Set the cover image id (a loose {@code media}-module ref). */
    public MediaBuilder coverImage(UUID mediaId) {
        this.coverImageId = mediaId;
        return this;
    }

    /** Assemble the {@link Media} value object from the collected images, videos and cover. */
    public Media build() {
        return new Media(images, videos, coverImageId);
    }
}