package com.example.demo.media.internal.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

/**
 * A set of bytes held in object storage: where it lives ({@code storageKey}), what it is
 * ({@code mimeType}), and how big it is ({@code fileSizeBytes}). Shared by every media aggregate for
 * its original upload, and by each image {@link Rendition} for a derived size.
 */
@Embeddable
public record StoredFile(

        @Column(name = "storage_key")
        String storageKey,

        @Column(name = "mime_type")
        String mimeType,

        @Column(name = "file_size_bytes")
        long fileSizeBytes) {

    public StoredFile {
        if (storageKey == null || storageKey.isBlank()) {
            throw new IllegalArgumentException("storageKey must not be blank");
        }
        if (mimeType == null || mimeType.isBlank()) {
            throw new IllegalArgumentException("mimeType must not be blank");
        }
        if (fileSizeBytes < 0) {
            throw new IllegalArgumentException("fileSizeBytes must not be negative, got " + fileSizeBytes);
        }
    }
}