package com.example.demo.media.internal.domain;

import com.example.demo.media.ImageVariant;

/**
 * Which artifact of a media item an object holds — the last segment of a {@link MediaObjectRef}'s key.
 *
 * <p>The wire literal is declared explicitly rather than derived from {@link #name()} on purpose: these strings
 * are part of a <em>public URL contract</em> that the frontend composes independently (see
 * {@link MediaObjectRef}). Deriving them from the constant name would mean an ordinary Java rename silently
 * breaks every image on the site. {@link MediaObjectRefTest} pins each literal for the same reason.
 */
public enum MediaObjectSlot {

    /** The bytes as uploaded — the archival source, and what non-image media serves. */
    ORIGINAL("original"),

    /** Derived image sizes, one per {@link ImageVariant}. */
    THUMBNAIL("thumbnail"),
    MEDIUM("medium"),
    LARGE("large");

    private final String key;

    MediaObjectSlot(String key) {
        this.key = key;
    }

    /** The literal used in the storage key, and therefore in the CDN URL. */
    public String key() {
        return key;
    }

    /** The slot holding the rendition for {@code variant}. */
    public static MediaObjectSlot fromVariant(ImageVariant variant) {
        return switch (variant) {
            case THUMBNAIL -> THUMBNAIL;
            case MEDIUM -> MEDIUM;
            case LARGE -> LARGE;
        };
    }
}
