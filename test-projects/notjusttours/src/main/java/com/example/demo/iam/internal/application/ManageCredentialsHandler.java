package com.example.demo.iam.internal.application;

import com.example.demo.iam.IamException;
import com.example.demo.iam.ManageCredentialsUseCase;
import com.example.demo.iam.SignupSource;
import com.example.demo.iam.internal.domain.user.Credential;
import com.example.demo.iam.internal.domain.user.User;
import com.example.demo.iam.internal.domain.user.UserRepository;
import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.Result;
import java.time.Clock;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.annotation.Transactional;

/**
 * Implements {@link ManageCredentialsUseCase}. The exchange half mirrors
 * {@link AuthenticateUserHandler}'s OAuth branch (same client, same opaque {@code IdentityProviderError}
 * on failure); the difference is what happens with the verified identity — it is attached to the CALLER's
 * account instead of resolving one. The provider's email may differ from the account's: the subject is
 * the identity, the email is scenery, so a mismatch is logged and linked, not refused.
 */
@UseCase
class ManageCredentialsHandler implements ManageCredentialsUseCase {

    private static final Logger log = LoggerFactory.getLogger(ManageCredentialsHandler.class);

    private final UserRepository users;
    private final OAuthIdentityClient oauthClient;
    private final Clock clock;

    ManageCredentialsHandler(UserRepository users, OAuthIdentityClient oauthClient, Clock clock) {
        this.users = users;
        this.oauthClient = oauthClient;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public List<SignInMethod> list(UUID userId) {
        return users.findById(userId)
                .map(user -> user.credentials().all().stream()
                        .map(row -> new SignInMethod(row.credential().source(),
                                row.credential().providerEmail(), row.linkedAt()))
                        .toList())
                .orElse(List.of());
    }

    @Override
    @Transactional
    public Result<Void, IamException> link(UUID userId, SignupSource provider, String authorizationCode) {
        if (provider == SignupSource.EMAIL) {
            throw new IllegalArgumentException("a password is not linked; it is set through its own flow");
        }
        return users.findById(userId)
                .<Result<Void, IamException>>map(user -> {
                    OAuthIdentityClient.OAuthIdentity identity;
                    try {
                        identity = oauthClient.exchange(provider, authorizationCode);
                    } catch (RuntimeException ex) {
                        log.warn("OAuth code exchange with {} failed during linking", provider, ex);
                        return Result.failure(new IamException.IdentityProviderError(provider.name()));
                    }
                    if (identity == null || identity.providerUserId() == null) {
                        return Result.failure(new IamException.IdentityProviderError(provider.name()));
                    }
                    if (users.findByProviderUserId(provider, identity.providerUserId()).isPresent()) {
                        // The caller's own repeat and somebody else's identity answer alike, on purpose —
                        // confirming that an identity lives on a DIFFERENT account would leak who signs in how.
                        return Result.failure(new IamException.IdentityAlreadyLinked());
                    }
                    if (identity.email() != null && !identity.email().equalsIgnoreCase(user.email().value())) {
                        log.info("Linking {} identity to account {} with a different provider email", provider,
                                userId);
                    }
                    if (!user.linkCredential(Credential.oauth(provider, identity.providerUserId(),
                            identity.email(), identity.displayName()), clock.instant())) {
                        return Result.failure(new IamException.IdentityAlreadyLinked());
                    }
                    users.save(user);
                    return Result.success(null);
                })
                .orElseGet(() -> Result.failure(new IamException.UserNotFound(userId)));
    }

    @Override
    @Transactional
    public Result<Void, IamException> unlink(UUID userId, SignupSource provider) {
        if (provider == SignupSource.EMAIL) {
            throw new IllegalArgumentException("a password is not unlinked; this platform does not remove it");
        }
        return users.findById(userId)
                .<Result<Void, IamException>>map(user -> {
                    try {
                        if (user.unlinkCredential(provider, clock.instant())) {
                            users.save(user);
                        }
                        // Never linked = already the asked-for state — a quiet, idempotent success.
                        return Result.success(null);
                    } catch (IllegalStateException lastOne) {
                        return Result.failure(new IamException.LastSignInMethod());
                    }
                })
                .orElseGet(() -> Result.failure(new IamException.UserNotFound(userId)));
    }
}
