package com.example.demo.catalog.internal.queries.views;

import java.time.Instant;
import java.util.UUID;

/**
 * One admin-only document, as the admin API serves it. The client fetches bytes from
 * {@code GET /api/media/{mediaId}} — auth-checked there (PRIVATE media answers admins only), so this row
 * can carry the id without leaking anything.
 */
public record AdminDocumentRow(UUID id, UUID mediaId, String filename, String mimeType, long sizeBytes,
        String uploaderName, Instant createdAt, boolean isImage) {
}
