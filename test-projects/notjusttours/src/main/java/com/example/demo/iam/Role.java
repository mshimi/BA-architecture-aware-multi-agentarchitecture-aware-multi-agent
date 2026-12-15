package com.example.demo.iam;

/**
 * The role a {@code User} holds — drives coarse authorization across the platform. Public API of the
 * {@code iam} module so the security layer and other modules can branch on a user's role.
 *
 * <p>Only the roles an authenticated user can actually have. "Guest" (an unauthenticated visitor that
 * can still fill a cart) is deliberately <strong>not</strong> here — it is the absence of a user, a
 * session/security-layer concern, not a persisted {@code User} attribute.
 */
public enum Role {

    /** A registered end-user who books excursions. */
    CUSTOMER,

    /** A partner that supplies excursions / transfers. */
    SUPPLIER,

    /** Internal staff member. */
    ADMIN
}