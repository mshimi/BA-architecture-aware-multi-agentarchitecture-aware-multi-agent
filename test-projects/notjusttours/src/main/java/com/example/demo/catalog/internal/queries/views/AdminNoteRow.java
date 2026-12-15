package com.example.demo.catalog.internal.queries.views;

import java.time.Instant;
import java.util.UUID;

/** One admin-only note, as the admin API serves it. Never joined into any supplier/customer view. */
public record AdminNoteRow(UUID id, String body, UUID authorAdminId, String authorName, Instant createdAt) {
}
