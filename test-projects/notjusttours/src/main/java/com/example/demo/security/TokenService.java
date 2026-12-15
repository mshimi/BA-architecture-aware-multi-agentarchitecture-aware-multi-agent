package com.example.demo.security;

import com.example.demo.iam.AuthenticatedUser;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * API edge of the {@code security} module: mints signed access tokens (JWTs). For a signed-in user the
 * token carries the identity claims + authorities derived from role and permissions; for an anonymous
 * visitor a long-lived <em>guest token</em> carries only a {@code guestId}, so a guest's actions (e.g. a
 * cart) can be attributed and later merged into the account they sign in with.
 *
 * <p>Public API so the delivery layer can mint a token after the iam use case authenticates a user, and
 * mint a guest token on first visit. The implementation is hidden under {@code internal}.
 */
public interface TokenService {

    /**
     * Mint a signed access token for the authenticated user. For an administrator the token also carries the
     * permission codes currently granted to them (as {@code PERM_<code>} authorities), resolved from the
     * {@code admin} module at mint time — which is why a permission change ends the admin's sessions: the next
     * sign-in mints the new set.
     */
    String issue(AuthenticatedUser user);

    /**
     * Mint a signed access token carrying exactly these admin permission codes instead of resolving them — for
     * the dev-profile injection (whose admin has no account to resolve from) and for tests. Ignored for any role
     * but {@code ADMIN}.
     */
    String issue(AuthenticatedUser user, Set<String> adminPermissionCodes);

    /** Mint a long-lived guest token carrying {@code guestId} (subject) and {@code ROLE_GUEST}. */
    String issueGuest(UUID guestId);

    /**
     * Read the {@code guestId} from a guest token, or empty if the token is absent, invalid/expired, or
     * not a guest token (so a stolen customer token can never be passed off as a guest id at merge time).
     */
    Optional<UUID> readGuestId(String token);

    /**
     * Resolve a raw access token to the visitor's {@link UserRole} (guest or authenticated), or empty when the token
     * is absent or invalid. For callers that must know the visitor on a path where the security layer ignores the
     * token (the token-blind {@code /api/public/**} storefront reads), so {@code @CurrentUser} can't be used.
     */
    Optional<UserRole> resolve(String token);

    /**
     * A fresh token continuing the same session, or empty when this one must not be slid forward — it is a guest
     * token (which never expires), it is still more than half-valid, or its session has already run longer than
     * {@code app.auth.session-max} and the user has to sign in again.
     *
     * <p>Lets an active session outlive a single token's TTL without the hard stop mid-checkout that a 1h token
     * used to impose, while the session ceiling keeps it from being extended indefinitely. The claims are copied,
     * so a role change only lands when the current token expires.
     */
    Optional<String> renew(String token);
}