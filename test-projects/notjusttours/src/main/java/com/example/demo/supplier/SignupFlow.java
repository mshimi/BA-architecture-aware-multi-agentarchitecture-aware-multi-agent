package com.example.demo.supplier;

/**
 * How a supplier was created — set once at registration, never changes. An {@link #ADMIN_CREATED} supplier
 * is admin-controlled and goes live immediately ({@link SupplierStatus#ACTIVE}); a
 * {@link #SELF_REGISTRATION} starts in {@link SupplierStatus#DRAFT} pending admin review.
 *
 * <p>Part of the {@code supplier} module's public API (module root).
 */
public enum SignupFlow {

    SELF_REGISTRATION,
    ADMIN_CREATED
}
