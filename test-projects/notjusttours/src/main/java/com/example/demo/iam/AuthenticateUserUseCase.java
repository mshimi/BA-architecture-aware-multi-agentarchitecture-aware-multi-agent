package com.example.demo.iam;

import com.example.demo.language.Language;
import com.example.demo.shared.domain.Result;
import com.example.demo.shared.inputs.Email;
import com.example.demo.shared.inputs.UserName;
import com.example.demo.shared.inputs.UserPassword;

/**
 * Use case: authenticate a user — register a new account or sign an existing one in, via
 * email/password or an OAuth provider. Login and registration are unified here: for OAuth they are the
 * same find-or-create operation, and the email flows share most of the pipeline.
 */
public interface AuthenticateUserUseCase {

    /**
     * Authenticate the request. Returns the {@link AuthenticatedUser} on success or a typed
     * {@link IamException} on a domain failure (duplicate email, bad credentials, …) — so callers fold
     * the outcome to a response instead of catching exceptions for expected flows.
     */
    Result<AuthenticatedUser, IamException> execute(Command command);

    /** An authentication request. Sealed so the handler can exhaustively {@code switch}. */
    sealed interface Command {
    }

    /**
     * Register a new account with email + password.
     *
     * @param rawPassword        the plaintext password — hashed by the handler; never stored or logged as-is
     * @param preferredLanguage  storefront language code selected at sign-up (or {@code null}) — passed
     *                           through to the {@code UserRegistered} event so the customer profile is seeded
     * @param preferredCurrency  storefront currency code selected at sign-up (or {@code null})
     */
    record RegisterWithEmail(UserName userName, Email email, UserPassword rawPassword,
                             Language preferredLanguage, String preferredCurrency) implements Command {

        /** Register with a known signup language but no currency. */
        public RegisterWithEmail(UserName userName, Email email, UserPassword rawPassword, Language preferredLanguage) {
            this(userName, email, rawPassword, preferredLanguage, null);
        }

        /**
         * Register without any signup-locale context — the profile is then created with no language or currency
         * preference, which is honest: nothing told us what the visitor was reading.
         */
        public RegisterWithEmail(UserName userName, Email email, UserPassword rawPassword) {
            this(userName, email, rawPassword, null, null);
        }
    }

    /**
     * Login with email + password.
     *
     * @param rawPassword the plaintext password — hashed by the handler; never stored or logged as-is
     */
    record WithEmail(Email email, UserPassword rawPassword) implements Command {
    }

    /**
     * Authenticate via Google OAuth (registers on first sign-in, logs in thereafter).
     *
     * @param authorizationCode the code returned to the OAuth callback; the handler exchanges it for
     *                          the verified identity (sub / email / name) via the OAuth client port
     * @param preferredLanguage the storefront language the visitor is signing up in (or {@code null}) — used
     *                          only when this sign-in <em>registers</em> them; a returning user keeps the
     *                          language already on their profile. Providers do not tell us this, so it has to
     *                          come from our own request.
     */
    record WithGoogle(String authorizationCode, Language preferredLanguage) implements Command {

        /** Authenticate without any signup-locale context. */
        public WithGoogle(String authorizationCode) {
            this(authorizationCode, null);
        }
    }

    /**
     * Authenticate via Apple OAuth (registers on first sign-in, logs in thereafter).
     *
     * @param authorizationCode the code returned to the OAuth callback; the handler exchanges it for
     *                          the verified identity via the OAuth client port
     * @param preferredLanguage the storefront language the visitor is signing up in (or {@code null}); applied
     *                          only on the sign-in that registers them.
     */
    record WithApple(String authorizationCode, Language preferredLanguage) implements Command {

        /** Authenticate without any signup-locale context. */
        public WithApple(String authorizationCode) {
            this(authorizationCode, null);
        }
    }

    /**
     * Authenticate via Facebook OAuth (registers on first sign-in, logs in thereafter).
     *
     * @param authorizationCode the code returned to the OAuth callback; the handler exchanges it for
     *                          the verified identity via the OAuth client port
     * @param preferredLanguage the storefront language the visitor is signing up in (or {@code null}); applied
     *                          only on the sign-in that registers them.
     */
    record WithFacebook(String authorizationCode, Language preferredLanguage) implements Command {

        /** Authenticate without any signup-locale context. */
        public WithFacebook(String authorizationCode) {
            this(authorizationCode, null);
        }
    }
}