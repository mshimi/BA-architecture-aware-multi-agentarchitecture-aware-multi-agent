package com.example.demo.media.internal.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

/**
 * The entity a media item belongs to, referenced polymorphically by type + id (e.g. an excursion, a
 * city). A deliberate <strong>ID reference</strong> — never a JPA relationship — so the media module
 * stays decoupled from the owning modules.
 */
@Embeddable
public record MediaOwner(

        @Column(name = "entity_type")
        String entityType,

        @Column(name = "entity_id")
        String entityId) {

    public MediaOwner {
        if (entityType == null || entityType.isBlank()) {
            throw new IllegalArgumentException("Media owner entityType must not be blank");
        }
        if (entityId == null || entityId.isBlank()) {
            throw new IllegalArgumentException("Media owner entityId must not be blank");
        }
    }
}