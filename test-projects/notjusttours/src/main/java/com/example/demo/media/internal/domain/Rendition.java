package com.example.demo.media.internal.domain;

import com.example.demo.media.ImageVariant;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.Embedded;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;

/**
 * A derived size of an image {@link Media} — an {@link ImageVariant} paired with the {@link StoredFile} that holds
 * its bytes. A value object owned by, and reached only through, the {@code Media} aggregate root.
 *
 * <p>Renditions are JPEG (the encoder's output format; the exact type is on {@link StoredFile#mimeType()}), so
 * animation and alpha are not preserved — the original keeps those. The key holds no extension, so the stored
 * content type is what tells a client what it received.
 */
@Embeddable
public record Rendition(

        @Enumerated(EnumType.STRING)
        @Column(name = "variant")
        ImageVariant variant,

        @Embedded
        StoredFile file) {

    public Rendition {
        if (variant == null) {
            throw new IllegalArgumentException("Rendition variant must not be null");
        }
        if (file == null) {
            throw new IllegalArgumentException("Rendition file must not be null");
        }
    }
}