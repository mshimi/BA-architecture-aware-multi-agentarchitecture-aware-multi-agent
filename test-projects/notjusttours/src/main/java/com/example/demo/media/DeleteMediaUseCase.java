package com.example.demo.media;

import java.util.UUID;

/**
 * Use case: delete media, addressing the target three ways. Deletion removes both the stored objects
 * and the database rows.
 *
 * <ul>
 *   <li>{@link ById} — a single media item.</li>
 *   <li>{@link ByParent} — every media belonging to a parent entity (e.g. all of an excursion's).</li>
 *   <li>{@link ByParentId} — every media whose parent has the given id, regardless of parent type.</li>
 *   <li>{@link ByOwner} — every media owned by a user (the owner of private media).</li>
 * </ul>
 */
public interface DeleteMediaUseCase {

    void execute(Command command);

    /** A delete request. Sealed so the handler can exhaustively {@code switch}. */
    sealed interface Command {
    }

    /** Delete one media item by its id. */
    record ById(UUID mediaId) implements Command {
        public ById {
            if (mediaId == null) {
                throw new IllegalArgumentException("mediaId must not be null");
            }
        }
    }

    /** Delete all media belonging to the given parent entity (type + id). */
    record ByParent(String parentType, String parentId) implements Command {
        public ByParent {
            if (parentType == null || parentType.isBlank()) {
                throw new IllegalArgumentException("parentType must not be blank");
            }
            if (parentId == null || parentId.isBlank()) {
                throw new IllegalArgumentException("parentId must not be blank");
            }
        }
    }

    /** Delete all media whose parent has the given id, regardless of parent type. */
    record ByParentId(String parentId) implements Command {
        public ByParentId {
            if (parentId == null || parentId.isBlank()) {
                throw new IllegalArgumentException("parentId must not be blank");
            }
        }
    }

    /** Delete all media owned by the given user. */
    record ByOwner(String ownerId) implements Command {
        public ByOwner {
            if (ownerId == null || ownerId.isBlank()) {
                throw new IllegalArgumentException("ownerId must not be blank");
            }
        }
    }
}