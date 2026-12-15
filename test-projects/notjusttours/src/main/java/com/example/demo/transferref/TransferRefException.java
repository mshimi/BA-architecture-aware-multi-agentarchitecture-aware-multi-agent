package com.example.demo.transferref;

import java.util.UUID;

/**
 * Sealed hierarchy of {@code transferref} domain-rule violations (the typed replacement for bare
 * {@link IllegalStateException}/{@link IllegalArgumentException}). Each variant is a {@code final}
 * {@link RuntimeException} implementing this interface, so it stays throwable while error handlers can
 * exhaustively {@code switch} when mapping failures to responses.
 */
public sealed interface TransferRefException {

    final class VehicleNotFound extends RuntimeException implements TransferRefException {
        public VehicleNotFound(UUID id) {
            super("Vehicle not found: " + id);
        }
    }

    final class TransferExtraNotFound extends RuntimeException implements TransferRefException {
        public TransferExtraNotFound(UUID id) {
            super("Transfer extra not found: " + id);
        }
    }

    final class TransferReviewPointNotFound extends RuntimeException implements TransferRefException {
        public TransferReviewPointNotFound(UUID id) {
            super("Transfer review point not found: " + id);
        }
    }

    /** The slug derived from a review point's English label is already taken by another point. */
    final class SlugAlreadyExists extends RuntimeException implements TransferRefException {
        public SlugAlreadyExists(String slug) {
            super("Slug already in use: " + slug);
        }
    }

    /** A vehicle with the same (make, model, category) identity already exists (case-insensitive) (F2). */
    final class DuplicateVehicle extends RuntimeException implements TransferRefException {
        public DuplicateVehicle(String make, String model) {
            super("A vehicle '" + make + " " + model + "' already exists in this category");
        }
    }

    /** A transfer extra with the same English title already exists (case-insensitive) (F2). */
    final class DuplicateTransferExtra extends RuntimeException implements TransferRefException {
        public DuplicateTransferExtra(String englishTitle) {
            super("A transfer extra titled '" + englishTitle + "' already exists");
        }
    }
}
