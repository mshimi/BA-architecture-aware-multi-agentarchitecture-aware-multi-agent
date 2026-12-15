package com.example.demo.media;

import java.time.Instant;
import java.util.UUID;

/**
 * Domain events for the media module.
 *
 * Includes events published by outside modules to request deletions,
 * and events published by the media module once an asset is actually deleted.
 */
public sealed interface MediaEvent {

    Instant occurredAt();

    // ========================================================================
    // 1. REQUEST EVENTS (Published BY outside modules, LISTENED TO by Media)
    // ========================================================================

    sealed interface DeleteRequested extends MediaEvent {

        record ById(String mediaId, Instant occurredAt) implements DeleteRequested {
            public ById(String mediaId) {
                this(mediaId, Instant.now());
            }
        }

        record ByParent(String parentType, String parentId, Instant occurredAt) implements DeleteRequested {
            public ByParent(String parentType, String parentId) {
                this(parentType, parentId, Instant.now());
            }
        }

        record ByParentId(String parentId, Instant occurredAt) implements DeleteRequested {
            public ByParentId(String parentId) {
                this(parentId, Instant.now());
            }
        }

        record ByOwner(String ownerId, Instant occurredAt) implements DeleteRequested {
            public ByOwner(String ownerId) {
                this(ownerId, Instant.now());
            }
        }
    }

    // ========================================================================
    // 2. LIFECYCLE EVENTS (Published BY Media, LISTENED TO by outside modules)
    // ========================================================================

    /**
     * Emitted by the Media module after a file and its database row are successfully deleted.
     */
    record Deleted(
            String mediaId,
            String parentType,
            String parentId,
            Instant occurredAt
    ) implements MediaEvent {
        public Deleted(String mediaId, String parentType, String parentId) {
            this(mediaId, parentType, parentId, Instant.now());
        }
    }

    /**
     * Emitted by the Media module when a new file is successfully stored.
     */
    record Created(
            String mediaId,
            String parentType,
            String parentId,
            Instant occurredAt
    ) implements MediaEvent {
        public Created(String mediaId, String parentType, String parentId) {
            this(mediaId, parentType, parentId, Instant.now());
        }
    }
}