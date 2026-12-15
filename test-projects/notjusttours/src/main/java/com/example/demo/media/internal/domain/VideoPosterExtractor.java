package com.example.demo.media.internal.domain;

import java.nio.channels.SeekableByteChannel;
import java.util.Optional;

/**
 * Port that extracts a still-frame poster image from an uploaded video — the cover shown before playback.
 * Pure transformation: it decodes a frame and hands back the encoded image bytes; it does not touch storage
 * (the caller stores the returned bytes as an image {@link Media} and links it to the video).
 *
 * <p>Extraction is <em>best-effort</em>: an unsupported codec/container, a corrupt file, or a decode error
 * yields {@link Optional#empty()} rather than throwing, so a video without an auto-cover still uploads
 * cleanly (an admin can attach one manually, or the frontend shows a placeholder).
 */
public interface VideoPosterExtractor {

    /**
     * Decode a representative frame of the video and return it as an encoded image, or empty if this
     * extractor cannot decode the given input. The caller owns and closes {@code video}.
     *
     * <p>Takes a <em>seekable</em> view rather than a stream because a container index is not necessarily at the
     * front of the file — in an MP4 written by a phone it is usually at the very end. Given only a stream, the
     * whole video would have to be copied somewhere seekable before a single frame could be read, which is a lot
     * of memory or disk to spend on one thumbnail.
     *
     * @param video    a seekable view of the stored original
     * @param mimeType the video's content type (e.g. {@code video/mp4}) — lets the extractor skip formats it
     *                 cannot decode without reading the bytes
     */
    Optional<Poster> extractPoster(SeekableByteChannel video, String mimeType);

    /**
     * Whether this extractor can decode the given content type at all. Lets a caller tell "no poster yet"
     * from "no poster ever" — the reconcile job uses it so it never keeps retrying a format that is
     * structurally undecodable here (e.g. WebM), while a genuinely failed MP4 attempt is retried.
     */
    boolean supports(String mimeType);

    /** An extracted poster: the encoded image bytes and the mime type they are encoded as. */
    record Poster(byte[] data, String mimeType) {
    }
}
