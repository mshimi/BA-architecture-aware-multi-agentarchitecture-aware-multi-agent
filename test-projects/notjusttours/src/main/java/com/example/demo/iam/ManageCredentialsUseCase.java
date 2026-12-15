package com.example.demo.iam;

import com.example.demo.shared.domain.Result;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * The signed-in account's sign-in methods — list them, link a new federated one, unlink one. Linking is
 * explicit and proof-in-hand (a fresh authorization code, exchanged server-side exactly like a login):
 * never automatic, because a provider vouching for an email address today does not prove the account's
 * owner asked to be reachable that way. See {@code docs/features/account-linking.md}.
 */
public interface ManageCredentialsUseCase {

    /** Every way into the account, oldest first. */
    List<SignInMethod> list(UUID userId);

    /**
     * Add {@code provider} as a way in, proving possession by exchanging {@code authorizationCode}.
     * Refused when that provider identity is already linked anywhere ({@code IdentityAlreadyLinked} —
     * deliberately without saying whose), or when the exchange fails ({@code IdentityProviderError}).
     */
    Result<Void, IamException> link(UUID userId, SignupSource provider, String authorizationCode);

    /**
     * Remove {@code provider} as a way in. A provider that was never linked is a quiet no-op; removing
     * the last way in is refused ({@code LastSignInMethod}). Passwords are not removable here at all.
     */
    Result<Void, IamException> unlink(UUID userId, SignupSource provider);

    /**
     * One way in. {@code providerEmail} is the provider's copy at link time (null on password rows);
     * {@code linkedAt} is null for the credential the account was born with.
     */
    record SignInMethod(SignupSource source, String providerEmail, Instant linkedAt) {
    }
}
