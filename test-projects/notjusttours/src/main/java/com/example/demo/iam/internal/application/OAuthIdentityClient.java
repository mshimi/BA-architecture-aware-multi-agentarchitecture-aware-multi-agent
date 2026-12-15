package com.example.demo.iam.internal.application;

import com.example.demo.iam.SignupSource;

/**
 * Port for resolving a verified external identity from an OAuth provider. Given the authorization code
 * the client sent us (authorization-code flow), the adapter exchanges it server-side for the provider's
 * tokens and returns the confirmed identity — the {@code sub} / email / display name the
 * {@link AuthenticateUserHandler} uses to find-or-create a {@code User}.
 *
 * <p>Framework- and HTTP-agnostic on purpose: the live adapter lives under {@code internal/infrastructure}
 * and talks to Google / Apple / Facebook; tests mock this port. Implementations throw a runtime exception
 * when the exchange fails (rejected code, network error, no email on the payload); the handler maps that
 * to {@link com.example.demo.iam.IamException.IdentityProviderError}.
 */
public interface OAuthIdentityClient {

    /**
     * Exchange the authorization code for the verified identity at {@code provider}.
     *
     * @param provider          the OAuth provider (never {@link SignupSource#EMAIL})
     * @param authorizationCode the single-use code the client obtained from the provider
     * @return the verified identity (provider subject id, email, display name)
     * @throws RuntimeException if the exchange fails or yields no usable identity
     */
    OAuthIdentity exchange(SignupSource provider, String authorizationCode);

    /**
     * A verified identity returned by an OAuth provider.
     *
     * @param providerUserId the provider subject ("sub") — stable per user, the find-or-create key
     * @param email          the verified email address
     * @param displayName    the user's display name (may be null/blank — some providers omit it on
     *                       repeat sign-ins; the handler falls back to the email local-part then)
     */
    record OAuthIdentity(String providerUserId, String email, String displayName) {
    }
}
