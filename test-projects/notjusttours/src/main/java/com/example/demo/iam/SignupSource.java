package com.example.demo.iam;

/**
 * The identity provider an account authenticates with — email + password, or one of the social providers.
 *
 * <p>Public API: it rides {@code IamEvent.UserRegistered} so a consumer can record <em>how</em> somebody signed
 * up, the same way {@link Role} does. Distinct from {@code SignupInitiator}, which is who created the account
 * and stays internal to {@code iam}.
 */
public enum SignupSource {

    /** Email + password. */
    EMAIL,

    /** Google OAuth (may have no password). */
    GOOGLE,

    /** Apple OAuth (may have no password). */
    APPLE,

    /** Facebook OAuth (may have no password). */
    FACEBOOK
}