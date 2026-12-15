package com.example.demo.media.internal.domain;

import com.example.demo.media.ImageVariant;
import java.util.List;

/**
 * Port that turns a source image into its derived web-size renditions. Pure transformation — it does
 * not touch storage; the use case stores the returned bytes and builds the {@link Rendition}s.
 */
public interface ImageProcessor {

    /** Produces one rendered image per {@link ImageVariant} size from the given source bytes. */
    List<RenderedImage> renditions(byte[] source);

    /** A resized image: which size it is, its encoded bytes, and the mime type they are encoded as. */
    record RenderedImage(ImageVariant variant, byte[] data, String mimeType) {
    }
}