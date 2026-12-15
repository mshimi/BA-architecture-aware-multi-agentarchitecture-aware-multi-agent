package com.example.demo.iam.internal.domain.token;

import java.util.Optional;

/**
 * Domain repository (port) for the {@link Token} aggregate — the single-token operations the email
 * verification / password reset use cases need: persisting a token (e.g. its consumed state) and looking
 * one up from the raw value presented in a link. Framework-agnostic; an adapter under
 * {@code internal/infrastructure} implements it over Spring Data JPA.
 *
 * <p>The lookup is scoped by {@link TokenType} so a confirm flow can only resolve a token of the kind it
 * expects (and never, say, consume a password-reset token to verify an email). Only the SHA-256 hash is
 * stored, so the adapter hashes {@code rawToken} before querying.
 */
public interface TokenRepository {

    Token save(Token token);

    /** Look a token up by the raw value from a link, restricted to the given {@code type}. */
    Optional<Token> findByRawToken(String rawToken, TokenType type);
}
