package com.example.demo.media;

/**
 * The derived web sizes an {@code Image} is rendered into for responsive delivery.
 *
 * <p>Only the three sizes a tours UI actually serves — used together as a responsive
 * {@code srcset} (cards → mobile hero → desktop hero). The original upload is kept by the
 * {@code Image} aggregate itself as the archival source and is <em>not</em> a variant here.
 *
 * <p>Format is not part of the variant: renditions are JPEG-encoded (the exact type lives on the rendition's
 * {@code mimeType}), so there are no per-format entries.
 *
 * <p>Part of the {@code media} module's public API (module root) so consumers can request a size.
 */
public enum ImageVariant {

    /** ~320w — grid cards, list rows, gallery thumbnails. */
    THUMBNAIL,

    /** ~768w — mobile / tablet hero, card detail. */
    MEDIUM,

    /** ~1600w — desktop hero, detail page. */
    LARGE
}