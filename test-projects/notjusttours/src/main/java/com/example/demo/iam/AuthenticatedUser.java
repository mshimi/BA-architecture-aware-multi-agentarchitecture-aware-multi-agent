package com.example.demo.iam;

import com.example.demo.shared.inputs.Email;
import java.util.UUID;

/**
 * The successful result of {@link AuthenticateUserUseCase} — the now-authenticated user's identity
 * plus its {@link #role}, <strong>delivery-neutral</strong> on purpose.
 *
 * <p>The use case never deals in cookies or tokens. Each channel builds its own artifact from this
 * value: the web (JTE) adapter establishes a server-side session + cookie, the API adapter mints a
 * JWT — both deriving authorities from {@code role}. {@code newlyRegistered} lets a channel branch
 * (e.g. web → onboarding, API → {@code 201}).
 *
 * <p><strong>{@code canAuthenticate} is a hard rule, not a hint: a channel must not mint any session
 * material — cookie, JWT, server session — when it is {@code false}.</strong> The case that matters is
 * registration with an email address: the account exists and is described here, but it is
 * {@code PENDING_VERIFICATION} and therefore not allowed to sign in. Handing it a token anyway would
 * reduce the email-ownership check to a formality — you could register with someone else's address and
 * act as them immediately, while a login one second later would be refused.
 *
 * @param supplierId      the linked supplier when {@code role == SUPPLIER}; {@code null} otherwise
 * @param canAuthenticate whether this account may hold a session right now (false while it still has to
 *                        confirm its email)
 */
public record AuthenticatedUser(
        UUID userId,
        Email email,
        String displayName,
        Role role,
        UUID supplierId,
        boolean newlyRegistered,
        boolean canAuthenticate) {

    /**
     * For the common case of an account that is cleared to sign in. Every path that produces a user who is
     * <em>not</em> cleared must use the full constructor and say so explicitly.
     */
    public AuthenticatedUser(UUID userId, Email email, String displayName, Role role,
            UUID supplierId, boolean newlyRegistered) {
        this(userId, email, displayName, role, supplierId, newlyRegistered, true);
    }
}
