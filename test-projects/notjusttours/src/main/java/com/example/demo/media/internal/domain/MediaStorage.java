package com.example.demo.media.internal.domain;

import java.io.InputStream;
import java.nio.channels.SeekableByteChannel;
import java.time.Duration;
import java.util.Optional;
import java.util.Set;

/**
 * Port over object storage for media bytes. The single seam that makes storage swappable: a local filesystem
 * adapter for development, a cloud adapter in production — the rest of the module is untouched.
 *
 * <p>The <em>caller</em> chooses the key, by handing over a {@link MediaObjectRef}. That is a deliberate
 * inversion: keys are derivable from the media id so a client can address an object directly (see
 * {@link MediaObjectRef}), which in turn means the id must be allocated before the bytes are stored.
 */
public interface MediaStorage {

    /**
     * Streams {@code content} into storage at {@code ref}'s key and returns a descriptor of where it landed, what
     * it is, and how big it turned out. Overwrites whatever was at that key. The caller owns and closes
     * {@code content}.
     *
     * <p>{@code downloadFilename}, when set, is the name a browser should save the object as — written as
     * durable object metadata so it applies whether the bytes are served by this application or fetched straight
     * from storage. Null means "display inline".
     */
    StoredFile store(InputStream content, String mimeType, MediaObjectRef ref, String downloadFilename);

    /**
     * Moves an already-uploaded staged object to its final key, giving it the metadata a verified object should
     * carry, and returns a descriptor of the result. The staged object is left in place for the caller to delete.
     *
     * <p>A copy within storage rather than a read-and-rewrite: the bytes never enter this process, which is the
     * entire point of having let the client upload them directly. A 100 MB video that streamed through here on the
     * way in would only have moved the bottleneck one step later.
     */
    StoredFile ingestStaged(String stagingKey, MediaObjectRef ref, String mimeType, String downloadFilename);

    /** Opens a read stream for the object at {@code storageKey}. Caller closes. */
    InputStream open(String storageKey);

    /**
     * Opens a read stream over the byte range {@code [start, endInclusive]} of the object at {@code storageKey}
     * — the primitive behind HTTP range (partial-content) video streaming. The returned stream yields exactly
     * {@code endInclusive - start + 1} bytes. Caller closes. {@code start}/{@code endInclusive} must be within
     * the object (the caller clamps them against the known size first).
     */
    InputStream openRange(String storageKey, long start, long endInclusive);

    /**
     * Opens a <em>seekable</em> view of the object at {@code storageKey}. Caller closes.
     *
     * <p>For readers that jump around rather than stream: a video demuxer has to find the container index before it
     * can decode anything, and in an MP4 that index may sit at either end of the file. Given only a stream, the only
     * way to satisfy it is to copy the whole object somewhere seekable first — which on a container with an in-memory
     * temp filesystem means holding an entire video in RAM to extract one frame from it. A seekable view lets the
     * reader fetch the few regions it actually needs.
     */
    SeekableByteChannel openSeekable(String storageKey);

    /**
     * What storage actually holds at {@code storageKey}, or empty if there is no object there.
     *
     * <p>Authoritative rather than declared — which is what makes it usable both to verify an upload the
     * application never saw the bytes of, and to answer "the row exists but the object is gone" as a 404 instead
     * of failing mid-response.
     */
    Optional<ObjectStat> stat(String storageKey);

    /** Removes the object at {@code storageKey}; no-op if it is already gone. */
    void delete(String storageKey);

    /**
     * Storage keys of objects last modified before {@code now - minimumAge}. The age window is a grace
     * period so an object whose owning {@code Media} row is still being written (or just committed) is
     * not mistaken for an orphan. Used by the orphaned-media sweep.
     *
     * <p>Only keys in <em>this</em> store's key space are returned. An implementation that shares a volume or
     * bucket with another store (e.g. the staging store) must exclude the foreign subtrees — their objects are
     * referenced by other tables, so reporting them here would have the sweep delete live data.
     */
    Set<String> keysOlderThan(Duration minimumAge);

    /** Size and content type as storage reports them, independent of what any client claimed. */
    record ObjectStat(long sizeBytes, String mimeType) {
    }
}
