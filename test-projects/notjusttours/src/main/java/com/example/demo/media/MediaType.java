package com.example.demo.media;

/**
 * The kind of a {@code Media} item — the discriminator on the single media aggregate. Ported from
 * the Go {@code mediadomain.MediaType}.
 *
 * <p>Part of the {@code media} module's public API (module root) so other modules can branch on a
 * media item's kind without reaching into the module's internals.
 */
public enum MediaType {

    /** A raster image — the only kind that carries resized {@code ImageVariant} renditions. */
    IMAGE,

    /** A video — streamed by byte-range; carries a separate poster image. */
    VIDEO,

    /** A document / arbitrary file (e.g. PDF) — stored as-is, no renditions or poster. */
    FILE
}