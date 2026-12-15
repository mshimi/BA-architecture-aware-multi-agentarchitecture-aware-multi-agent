package com.example.demo.review;

import java.util.UUID;

/**
 * The review module's web-mappable failures. Sealed so the module advice can list the members explicitly
 * (the interface itself cannot be named in an {@code @ExceptionHandler} — the members extend
 * {@code RuntimeException}). Domain rule violations stay {@code IllegalStateException} from the aggregate
 * and are mapped to 409 by the module advice.
 */
public sealed interface ReviewException {

    /** Unknown id — or a review that exists but belongs to someone else (deliberately indistinguishable). */
    final class ReviewNotFound extends RuntimeException implements ReviewException {
        public ReviewNotFound(UUID reviewId) {
            super("No review " + reviewId);
        }
    }

    /**
     * Nothing to review for this booking — unknown, someone else's, not an excursion, its trip not yet
     * recorded as completed, or completed without a supplier to review. Deliberately one exception for all
     * of them (the same no-existence-leak rule as {@link ReviewNotFound}): a caller can never probe whose a
     * booking is or how far along it stands.
     */
    final class NothingToReview extends RuntimeException implements ReviewException {
        public NothingToReview(String bookingReference) {
            super("Nothing to review for booking " + bookingReference);
        }
    }

    /** Seeding refused — an unknown excursion, or one with no supplier to hang the reviews on. */
    final class SeedingRefused extends RuntimeException implements ReviewException {
        public SeedingRefused(String reason) {
            super(reason);
        }
    }
}
