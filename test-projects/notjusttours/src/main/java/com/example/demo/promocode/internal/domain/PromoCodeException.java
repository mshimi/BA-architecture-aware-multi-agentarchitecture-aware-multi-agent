package com.example.demo.promocode.internal.domain;

import java.util.UUID;

/**
 * Sealed hierarchy of {@code promocode} domain-rule violations — an {@code abstract sealed class}
 * extending {@link RuntimeException} (the {@code MarkupException} pattern) so it stays
 * throwable/catchable while the closed set lets the admin controllers exhaustively {@code switch} over
 * a {@code PromoCodeException} when mapping failures to HTTP responses. Booking-time "code does not
 * apply" outcomes are <em>not</em> exceptions — they are {@code PromoCodeProvider.Failure} values.
 */
public abstract sealed class PromoCodeException extends RuntimeException {

    private PromoCodeException(String message) {
        super(message);
    }

    /** A create input carried a percentage outside 1–100. */
    public static final class InvalidPercentage extends PromoCodeException {
        public InvalidPercentage(int percentage) {
            super("promo code: percentage must be between 1 and 100, was " + percentage);
        }
    }

    /** A date window was half-set or inverted (both bounds required, from <= till). */
    public static final class InvalidWindow extends PromoCodeException {
        public InvalidWindow(String detail) {
            super("promo code: invalid window: " + detail);
        }
    }

    /** {@code maxRedemptions} must be at least 1 when set (null = unlimited). */
    public static final class InvalidMaxRedemptions extends PromoCodeException {
        public InvalidMaxRedemptions(int maxRedemptions) {
            super("promo code: maxRedemptions must be >= 1, was " + maxRedemptions);
        }
    }

    /** A custom code value does not match the allowed format (4–32 chars of A–Z, 0–9, '-'). */
    public static final class InvalidCode extends PromoCodeException {
        public InvalidCode(String code) {
            super("promo code: invalid code value: '" + code + "'");
        }
    }

    /** The (normalized) code value is already taken. */
    public static final class DuplicateCode extends PromoCodeException {
        public DuplicateCode(String code) {
            super("promo code: code already exists: " + code);
        }
    }

    /** A batch generation asked for an out-of-range count. */
    public static final class InvalidBatchSize extends PromoCodeException {
        public InvalidBatchSize(int count, int max) {
            super("promo code: batch count must be between 1 and " + max + ", was " + count);
        }
    }

    /** Batch generation requires a partner — a printed list is always somebody's list. */
    public static final class MissingPartner extends PromoCodeException {
        public MissingPartner() {
            super("promo code: a batch must be assigned to a partner");
        }
    }

    /** An operation targeted a promo code id that does not exist. */
    public static final class CodeNotFound extends PromoCodeException {
        public CodeNotFound(UUID codeId) {
            super("promo code: not found: " + codeId);
        }
    }

    /** Deactivate targeted a promo code that is already inactive. */
    public static final class AlreadyDeactivated extends PromoCodeException {
        public AlreadyDeactivated(UUID codeId) {
            super("promo code: already deactivated: " + codeId);
        }
    }

    /** An operation targeted a travel agency id that does not exist. */
    public static final class AgencyNotFound extends PromoCodeException {
        public AgencyNotFound(UUID agencyId) {
            super("travel agency: not found: " + agencyId);
        }
    }

    /** A write targeted a deactivated travel agency (e.g. adding a worker to it). */
    public static final class AgencyDeactivated extends PromoCodeException {
        public AgencyDeactivated(UUID agencyId) {
            super("travel agency: deactivated: " + agencyId);
        }
    }

    /** An operation targeted a partner (worker / promoter) id that does not exist. */
    public static final class PartnerNotFound extends PromoCodeException {
        public PartnerNotFound(UUID partnerId) {
            super("partner: not found: " + partnerId);
        }
    }

    /** A write targeted a deactivated partner (e.g. assigning new codes to them). */
    public static final class PartnerDeactivated extends PromoCodeException {
        public PartnerDeactivated(UUID partnerId) {
            super("partner: deactivated: " + partnerId);
        }
    }

    /** A create referenced a supplier id the supplier module does not know. */
    public static final class SupplierNotFound extends PromoCodeException {
        public SupplierNotFound(UUID supplierId) {
            super("promo code: supplier not found: " + supplierId);
        }
    }
}
