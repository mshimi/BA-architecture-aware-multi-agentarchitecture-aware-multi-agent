package com.example.demo.media;

import java.util.Optional;
import java.util.UUID;

/**
 * Read API for the <strong>bytes</strong> of public media, for modules that must embed an image in something they
 * generate rather than hand a browser a URL to fetch.
 *
 * <p>Added for the PDF travel voucher, which prints the company logo. The alternative — building
 * {@code apiUrl + "/api/media/" + id} and fetching it over HTTP, as {@code email} does for the logo in its mail
 * layout — is wrong for anything that needs the bytes in-process, for three reasons:
 *
 * <ul>
 *   <li>In production that URL is a <strong>302</strong> to the CDN or a signed URL, never the bytes, so a caller
 *       has to chase a redirect to another host: two network round trips on a synchronous request path.</li>
 *   <li>The first of those hops re-enters <em>this same instance</em> from the outside, occupying a second request
 *       thread while the first blocks on it. On a single-instance deployment that is a self-deadlock shape.</li>
 *   <li>{@code app.api.url} is blank in dev and test, so the fetch silently yields nothing everywhere except
 *       production — fine for a decorative mail header, not for a document's letterhead.</li>
 * </ul>
 *
 * <p>None of that is necessary, because the bytes are always reachable from inside: the media module opens them
 * straight from storage whether or not object storage is configured. This port exposes exactly that, and nothing
 * else.
 *
 * <p><strong>Public media only.</strong> The read is performed as an anonymous requester, so private media — today
 * that means support-ticket attachments — answers empty rather than leaking. A caller cannot use this to reach
 * something a browser could not.
 */
public interface PublicMediaQueries {

    /**
     * The bytes of a public media object.
     *
     * @param id      the media id
     * @param variant the desired image size, or {@code null} for the original. A missing rendition falls back to
     *                the original rather than answering empty.
     * @return the bytes and their content type, or empty when no such media exists, it is private, or it is larger
     *         than this port is willing to hold in memory
     */
    Optional<MediaBytes> publicBytes(UUID id, ImageVariant variant);

    /** An object's bytes, fully read, and the content type to declare for them. */
    record MediaBytes(byte[] content, String mimeType) {
    }
}
