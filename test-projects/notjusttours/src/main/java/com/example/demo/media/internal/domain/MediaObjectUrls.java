package com.example.demo.media.internal.domain;

import com.example.demo.media.MediaPrivacy;
import java.net.URI;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;

/**
 * Port over minting URLs that a browser can fetch an object from <em>directly</em>, bypassing this application.
 *
 * <p>Separate from {@link MediaStorage} on purpose. That port moves bytes; this one issues credentials, and the two
 * fail in unrelated ways — a signer misconfiguration, a clock skew or a missing IAM permission has nothing to do
 * with whether a read stream can be opened. Keeping them apart also spares the local filesystem adapter a pair of
 * methods it could only ever refuse.
 *
 * <p>Every method returns {@link Optional}, and there is always a bean: the local setup installs an adapter that
 * simply declines. So callers branch on the value, never on whether the collaborator exists, and the serving code
 * is the same shape in every environment — it asks for a link, and streams the bytes itself when there isn't one.
 */
public interface MediaObjectUrls {

    /**
     * A URL the browser may read the object at {@code storageKey} from, or empty if this deployment serves its own
     * bytes.
     *
     * <p>{@code privacy} decides the kind of URL, and is the caller's authoritative value rather than something
     * inferred: public objects get a plain, permanent URL that any cache may keep, while private objects get one
     * that carries its own authorisation and expires. It is the caller's job to have checked access <em>before</em>
     * asking — this method mints, it does not authorise.
     */
    Optional<MediaLink> readLink(String storageKey, MediaPrivacy privacy);

    /**
     * Somewhere the browser may PUT an object's bytes directly, or empty if this deployment takes uploads itself.
     *
     * <p>{@code stagingKey} is deliberately not a final media key. Signing a URL to where the object will
     * eventually live would publish whatever the client sent, at its real address, before anything had checked it
     * — arbitrary bytes under our own domain, cleaned up only if the client bothered to finish. Staged objects
     * live somewhere private instead, and are copied to their final key once verified.
     *
     * <p>The returned {@code headers} are <em>part of the signature</em>: a request that omits or alters one is
     * rejected by storage. That is what stops a captured URL being reused to overwrite something, or the content
     * type being swapped after the fact.
     *
     * <p>No size limit is expressed here, because a signed PUT cannot enforce one — the size is checked when the
     * upload is completed, and a storage lifecycle rule sweeps anything that never gets that far.
     */
    Optional<UploadTarget> uploadTarget(String stagingKey, String mimeType);

    /**
     * Where and how to send an object's bytes.
     *
     * @param url       absolute URL to send them to
     * @param method    HTTP method the signature covers
     * @param headers   headers the request must carry verbatim; they are signed, so they cannot be changed
     * @param expiresAt when the URL stops working
     */
    record UploadTarget(URI url, String method, Map<String, String> headers, Instant expiresAt) {

        public UploadTarget {
            if (url == null) {
                throw new IllegalArgumentException("url must not be null");
            }
            headers = headers == null ? Map.of() : Map.copyOf(headers);
        }
    }

    /**
     * Somewhere to fetch an object from, and when that stops being true.
     *
     * @param url       absolute URL the browser can issue a plain GET (or ranged GET) against
     * @param expiresAt when the URL stops working, or {@code null} if it never does — a public object's URL carries
     *                  no credential, so there is nothing to expire
     */
    record MediaLink(URI url, Instant expiresAt) {

        public MediaLink {
            if (url == null) {
                throw new IllegalArgumentException("url must not be null");
            }
        }

        /** A permanent, credential-free URL. */
        public static MediaLink permanent(URI url) {
            return new MediaLink(url, null);
        }
    }
}
