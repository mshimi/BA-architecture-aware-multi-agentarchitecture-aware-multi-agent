package com.example.demo.excursionref;

import java.util.UUID;

/**
 * Sealed hierarchy of {@code excursionref} domain-rule violations (the typed replacement for bare
 * {@link IllegalStateException}/{@link IllegalArgumentException}). Each variant is a {@code final}
 * {@link RuntimeException} implementing this interface, so it stays throwable while error handlers can
 * exhaustively {@code switch} when mapping failures to responses.
 */
public sealed interface ExcursionRefException {

    final class CategoryNotFound extends RuntimeException implements ExcursionRefException {
        public CategoryNotFound(UUID id) {
            super("Category not found: " + id);
        }
    }

    final class TagNotFound extends RuntimeException implements ExcursionRefException {
        public TagNotFound(UUID id) {
            super("Tag not found: " + id);
        }
    }

    final class InfoItemNotFound extends RuntimeException implements ExcursionRefException {
        public InfoItemNotFound(UUID id) {
            super("Info item not found: " + id);
        }
    }

    final class ReviewPointNotFound extends RuntimeException implements ExcursionRefException {
        public ReviewPointNotFound(UUID id) {
            super("Review point not found: " + id);
        }
    }

    final class BookingFieldNotFound extends RuntimeException implements ExcursionRefException {
        public BookingFieldNotFound(UUID id) {
            super("Booking field not found: " + id);
        }
    }

    /** A slug / code is already used by another category / tag / booking field. */
    final class SlugAlreadyExists extends RuntimeException implements ExcursionRefException {
        public SlugAlreadyExists(String slug) {
            super("Slug already in use: " + slug);
        }
    }

    /**
     * A bulk reorder did not list every row of the list exactly once — an id is missing, unknown, null or
     * duplicated. The order is a permutation of the whole list (active and inactive alike), never a subset.
     */
    final class InvalidReorder extends RuntimeException implements ExcursionRefException {
        public InvalidReorder(String message) {
            super(message);
        }
    }
}
