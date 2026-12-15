package com.example.demo.shared.idempotency;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * The two properties the whole convention leans on, proven against the real database with real
 * transaction boundaries (no {@code @Transactional} test wrapper — rollback semantics ARE the subject):
 * a repeat of a committed claim refuses, and a rolled-back claim frees its key for the retry.
 */
@SpringBootTest
class IdempotencyClaimsIntegrationTest {

    @Autowired
    IdempotencyClaims claims;

    @Autowired
    TransactionTemplate tx;

    @Test
    void aCommittedClaimRefusesItsRepeat() {
        String key = UUID.randomUUID().toString();

        tx.executeWithoutResult(status -> claims.claim("test-scope", key, null));

        assertThatExceptionOfType(IdempotencyClaims.DuplicateCommand.class)
                .isThrownBy(() -> tx.executeWithoutResult(status -> claims.claim("test-scope", key, null)));
    }

    @Test
    void aRolledBackClaimFreesTheKeyForTheRetry() {
        String key = UUID.randomUUID().toString();

        assertThatThrownBy(() -> tx.executeWithoutResult(status -> {
            claims.claim("test-scope", key, null);
            throw new IllegalStateException("the operation after the claim failed");
        })).isInstanceOf(IllegalStateException.class);

        // The failed attempt must not lock the customer out of retrying the same logical action.
        assertThatCode(() -> tx.executeWithoutResult(status -> claims.claim("test-scope", key, null)))
                .doesNotThrowAnyException();
    }

    @Test
    void scopesKeepKeysApart() {
        String key = UUID.randomUUID().toString();

        tx.executeWithoutResult(status -> claims.claim("scope-a", key, null));
        assertThatCode(() -> tx.executeWithoutResult(status -> claims.claim("scope-b", key, null)))
                .doesNotThrowAnyException();
    }
}
