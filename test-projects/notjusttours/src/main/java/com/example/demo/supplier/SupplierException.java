package com.example.demo.supplier;

import java.util.UUID;

/**
 * Sealed hierarchy of {@code supplier} domain-rule violations (the typed replacement for bare
 * {@link IllegalStateException}). Each variant is a {@code final} {@link RuntimeException} implementing this
 * interface, so it stays throwable while error handlers can exhaustively {@code switch} when mapping
 * failures to responses.
 *
 * <p>Pure value-object format errors (a blank required field, a malformed email / phone / IBAN / country
 * code) are surfaced as plain {@link IllegalArgumentException} from the value objects' constructors, matching
 * how the other modules report invalid input.
 */
public sealed interface SupplierException {

    /** No supplier exists with the given id. */
    final class SupplierNotFound extends RuntimeException implements SupplierException {
        public SupplierNotFound(UUID id) {
            super("Supplier not found: " + id);
        }
    }

    /** Another supplier already uses this slug. */
    final class SlugAlreadyExists extends RuntimeException implements SupplierException {
        public SlugAlreadyExists(String slug) {
            super("Slug already in use: " + slug);
        }
    }

    /** Validation was attempted on a supplier with no assigned service. */
    final class ServiceRequiredForValidation extends RuntimeException implements SupplierException {
        public ServiceRequiredForValidation(UUID id) {
            super("Supplier must have at least one service to be validated: " + id);
        }
    }

    /** Removing the last service of a validated supplier was rejected. */
    final class LastServiceCannotBeRemoved extends RuntimeException implements SupplierException {
        public LastServiceCannotBeRemoved(UUID id) {
            super("A validated supplier may not drop its last service: " + id);
        }
    }

    /** Suspension was attempted without a reason note. */
    final class SuspensionNoteRequired extends RuntimeException implements SupplierException {
        public SuspensionNoteRequired(UUID id) {
            super("A note (reason) is required to suspend a supplier: " + id);
        }
    }
}
