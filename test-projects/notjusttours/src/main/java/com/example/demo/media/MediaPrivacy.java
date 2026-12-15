package com.example.demo.media;

/**
 * Visibility of a media item — replaces the previous {@code boolean isPublic} flag so call sites
 * read intent rather than a bare true/false.
 *
 * <p>Part of the {@code media} module's public API (module root).
 */
public enum MediaPrivacy {

    /** Servable to anyone; safe to expose via a public/CDN URL. */
    PUBLIC,

    /** Requires authorization; streamed only through the app's access-checked endpoints. */
    PRIVATE
}