package com.example.demo.media.internal.domain;

import com.example.demo.media.ImageVariant;
import com.example.demo.media.MediaPrivacy;
import java.util.UUID;

/**
 * Where one of a media item's objects lives, as a triple of (privacy, media id, slot) rather than a string.
 * {@link #canonicalKey()} is the <strong>single</strong> place that composes the key — nothing else concatenates.
 *
 * <p>The key is deliberately <em>derivable from the media id</em>: {@code {public|private}/{mediaId}/{slot}}. That
 * is what lets the frontend build a CDN URL straight from the UUID it already holds, with no round-trip to mint
 * one, so public images and videos are read from the edge and never touch this application. The frontend mirrors
 * this format (see {@code src/modules/media/api/cdn.ts}); {@code MediaObjectRefTest} pins it on this side.
 *
 * <p>Deliberately <strong>no file extension</strong>. An extension would have to be derived from the mime type,
 * which the frontend does not know when it composes a URL from a bare id — so the object's stored content type
 * carries that information instead, and a downloadable name comes from {@code Content-Disposition}.
 *
 * <p>Two consequences worth stating so they are not re-litigated:
 * <ul>
 *   <li><em>Private keys are guessable from the media id.</em> Harmless: the private bucket grants no public read,
 *       so knowing an object's path buys nothing without a signature.</li>
 *   <li><em>Writes are idempotent.</em> A retried upload overwrites the same key instead of leaking a fresh
 *       orphan under a new random one, which is how the previous scheme behaved.</li>
 * </ul>
 */
public record MediaObjectRef(MediaPrivacy privacy, UUID mediaId, MediaObjectSlot slot) {

    /**
     * Top-level key segment per privacy. Kept in the key even where storage segregates by bucket: it keeps one key
     * string meaningful across every adapter, lets an adapter route on the prefix alone, and means a persisted
     * {@code StoredFile} identifies its object without also consulting {@link MediaAccess}.
     */
    public static final String PUBLIC_PREFIX = "public";
    public static final String PRIVATE_PREFIX = "private";

    public MediaObjectRef {
        if (privacy == null) {
            throw new IllegalArgumentException("privacy must not be null");
        }
        if (mediaId == null) {
            throw new IllegalArgumentException("mediaId must not be null");
        }
        if (slot == null) {
            throw new IllegalArgumentException("slot must not be null");
        }
    }

    /** The original upload's object. */
    public static MediaObjectRef original(MediaPrivacy privacy, UUID mediaId) {
        return new MediaObjectRef(privacy, mediaId, MediaObjectSlot.ORIGINAL);
    }

    /** The object holding {@code variant}'s rendition of {@code mediaId}. */
    public static MediaObjectRef rendition(MediaPrivacy privacy, UUID mediaId, ImageVariant variant) {
        return new MediaObjectRef(privacy, mediaId, MediaObjectSlot.fromVariant(variant));
    }

    /** The storage key, as persisted on {@link StoredFile} and as appended to the CDN base URL. */
    public String canonicalKey() {
        return prefix() + "/" + mediaId + "/" + slot.key();
    }

    /** This ref's privacy prefix — the segment an adapter routes on. */
    public String prefix() {
        return privacy == MediaPrivacy.PUBLIC ? PUBLIC_PREFIX : PRIVATE_PREFIX;
    }
}
