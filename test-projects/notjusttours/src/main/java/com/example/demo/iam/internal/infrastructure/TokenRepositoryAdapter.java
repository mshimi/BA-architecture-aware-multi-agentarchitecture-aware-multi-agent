package com.example.demo.iam.internal.infrastructure;

import com.example.demo.iam.internal.domain.token.Token;
import com.example.demo.iam.internal.domain.token.TokenRepository;
import com.example.demo.iam.internal.domain.token.TokenType;
import java.util.Optional;
import org.springframework.stereotype.Repository;

/**
 * Spring Data JPA adapter for the {@link TokenRepository} port. Hashes the presented raw token (only the
 * hash is persisted) and looks it up scoped to the expected {@link TokenType}.
 */
@Repository
class TokenRepositoryAdapter implements TokenRepository {

    private final TokenJpaRepository tokenRepository;

    TokenRepositoryAdapter(TokenJpaRepository tokenRepository) {
        this.tokenRepository = tokenRepository;
    }

    @Override
    public Token save(Token token) {
        return tokenRepository.save(token);
    }

    @Override
    public Optional<Token> findByRawToken(String rawToken, TokenType type) {
        return tokenRepository.findByTokenHashAndType(Token.hash(rawToken), type);
    }
}
