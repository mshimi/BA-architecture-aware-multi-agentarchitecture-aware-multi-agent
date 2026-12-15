package com.example.demo.media.internal.web;

import com.example.demo.media.internal.application.MediaContentResolver;
import java.time.Duration;
import java.time.Instant;
import org.springframework.http.CacheControl;

/**
 * How long a media response may be cached, decided in one place for every media endpoint.
 *
 * <p>The rule is simply: claim {@code immutable} only where it is true. Public media addressed by a key derived from
 * its id genuinely never changes — the bytes at {@code .../{id}/medium} are written once — so a year is honest and
 * lets a CDN keep it at the edge indefinitely. Three responses are <em>not</em> immutable and each gets its own
 * shorter policy:
 *
 * <ul>
 *   <li>an image whose requested rendition was not ready, so the original was substituted: the same URL will start
 *       answering with different bytes, and caching that for a year would pin the full-size original under a
 *       thumbnail URL permanently;</li>
 *   <li>a video's cover, which points at whichever poster is currently linked and can be replaced;</li>
 *   <li>anything private, which may never enter a shared cache.</li>
 * </ul>
 *
 * <p>Streaming and redirecting differ only in the private case. Private <em>bytes</em> must not be stored at all;
 * a private <em>redirect</em> may be reused briefly, because re-minting a signed URL for every attachment on every
 * render is pure waste — but never for longer than the URL it names remains valid.
 */
final class MediaCachePolicy {

    /** Public media at a key derived from its id: written once, never rewritten. */
    private static final Duration IMMUTABLE_TTL = Duration.ofDays(365);

    /**
     * A substituted rendition. Long enough to spare a gallery of thumbnails a request each, short enough that the
     * real rendition — which normally exists before the upload response returns — is picked up promptly.
     */
    private static final Duration FALLBACK_TTL = Duration.ofMinutes(1);

    /** A video cover, whose target can be replaced by an admin. Revalidated against the poster id. */
    static final Duration COVER_TTL = Duration.ofMinutes(5);

    /** Upper bound on reusing a redirect to a private object. */
    private static final Duration PRIVATE_REDIRECT_TTL = Duration.ofSeconds(60);

    private MediaCachePolicy() {
    }

    /** Policy for streaming a resolved media response ourselves. */
    static CacheControl forContent(MediaContentResolver.Content content) {
        return content.cacheable() ? publicPolicy(content.exactVariant()) : CacheControl.noStore();
    }

    /**
     * Policy for redirecting to a resolved media response.
     *
     * <p>Public is identical to streaming — the object at the far end is the same one, with the same permanence.
     * Private is capped so a cached redirect can never outlive the credential in the URL it names; otherwise a client
     * would keep following a link that storage has already begun rejecting.
     */
    static CacheControl forRedirect(MediaContentResolver.Content content, Instant now) {
        if (content.cacheable()) {
            return publicPolicy(content.exactVariant());
        }
        return privateRedirect(content.link().expiresAt(), now);
    }

    /**
     * Policy for a video stream or a redirect to one. A video has no renditions, so its object is written once at a
     * key derived from its id and never rewritten — the same immutable guarantee an image original gets.
     */
    static CacheControl forVideo(MediaContentResolver.VideoContent video, Instant now) {
        if (video.cacheable()) {
            return publicPolicy(true);
        }
        return video.hasLink() ? privateRedirect(video.link().expiresAt(), now) : CacheControl.noStore();
    }

    /** Policy for a video cover: cacheable but never immutable, since which poster is linked can change. */
    static CacheControl forCover(MediaContentResolver.Content content, Instant now) {
        if (content.cacheable()) {
            return CacheControl.maxAge(COVER_TTL).cachePublic();
        }
        return content.hasLink() ? privateRedirect(content.link().expiresAt(), now) : CacheControl.noStore();
    }

    private static CacheControl publicPolicy(boolean permanent) {
        return permanent
                ? CacheControl.maxAge(IMMUTABLE_TTL).cachePublic().immutable()
                : CacheControl.maxAge(FALLBACK_TTL).cachePublic();
    }

    private static CacheControl privateRedirect(Instant expiresAt, Instant now) {
        if (expiresAt == null) {
            return CacheControl.maxAge(PRIVATE_REDIRECT_TTL).cachePrivate();
        }
        Duration remaining = Duration.between(now, expiresAt);
        if (remaining.isNegative() || remaining.isZero()) {
            return CacheControl.noStore();
        }
        // Half the remaining life, so a response cached at the last permitted moment still names a live URL.
        Duration ttl = min(PRIVATE_REDIRECT_TTL, remaining.dividedBy(2));
        return ttl.isZero() ? CacheControl.noStore() : CacheControl.maxAge(ttl).cachePrivate();
    }

    private static Duration min(Duration a, Duration b) {
        return a.compareTo(b) <= 0 ? a : b;
    }
}
