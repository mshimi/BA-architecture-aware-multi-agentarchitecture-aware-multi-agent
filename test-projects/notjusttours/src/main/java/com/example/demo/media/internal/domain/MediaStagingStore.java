package com.example.demo.media.internal.domain;

import java.io.InputStream;

/**
 * A durable store for uploaded bytes awaiting processing — the staging area for the fire-and-forget upload path.
 * Distinct from {@link MediaStorage} (the final store) because the two have different lifecycles: the request thread
 * writes bytes here and returns, then a background thread moves them to the final store and creates the
 * {@link Media} row. Keeping a durable copy here is what makes the async path safe — if the background work fails or
 * the process restarts, the bytes are still there to retry from.
 *
 * <p><strong>Durability is the requirement, not locality.</strong> A local directory satisfies it only where the
 * process owns its disk; on ephemeral infrastructure a replaced instance takes its staged bytes with it and the
 * recovery job then retries a file that can never appear. So this port moves with {@link MediaStorage} rather than
 * staying local, and its cloud adapter keeps staged objects <em>private</em> — they are unverified bytes from a
 * client until processing has checked them, and must not be reachable by a browser in the meantime.
 */
public interface MediaStagingStore {

    /** Write {@code content} to staging and return where it landed. The caller owns and closes {@code content}. */
    StoredFile stage(InputStream content, String mimeType);

    /**
     * The staging key an upload for {@code mediaId} will occupy.
     *
     * <p>Needed because a direct upload has to be told where to send its bytes <em>before</em> it sends them — so
     * unlike {@link #stage}, the location cannot be discovered by writing. Derived from the media id so it is
     * stable across a retry: a client that begins twice with the same id overwrites rather than leaking a second
     * object.
     */
    String keyFor(java.util.UUID mediaId);

    /** Open a read stream for the staged object. Caller closes. */
    InputStream open(String stagingKey);

    /** Remove the staged object once it has been processed; no-op if already gone. */
    void delete(String stagingKey);
}
