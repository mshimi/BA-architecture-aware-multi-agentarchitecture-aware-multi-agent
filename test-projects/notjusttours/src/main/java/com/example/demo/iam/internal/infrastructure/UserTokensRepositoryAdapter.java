package com.example.demo.iam.internal.infrastructure;

import com.example.demo.iam.internal.domain.token.TokenType;
import com.example.demo.iam.internal.domain.token.UserTokens;
import com.example.demo.iam.internal.domain.token.UserTokensRepository;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.UUID;

@Repository
public class UserTokensRepositoryAdapter implements UserTokensRepository {

    private final TokenJpaRepository tokenRepository;

    public UserTokensRepositoryAdapter(TokenJpaRepository tokenRepository) {
        this.tokenRepository = tokenRepository;
    }


    @Override
    public UserTokens load(UUID userId, TokenType type, Instant now) {
        return UserTokens.reconstitute(userId, type,
                tokenRepository.findByUserIdAndTypeAndConsumedAtIsNullAndExpiresAtAfter(userId, type, now));
    }

    @Override
    public void save(UserTokens userTokens) {
        tokenRepository.saveAll(userTokens.members());
    }
}
