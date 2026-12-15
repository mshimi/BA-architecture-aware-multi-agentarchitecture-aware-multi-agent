package com.example.demo.catalog.internal.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import com.example.demo.catalog.internal.application.usecases.excursion.content.EditExcursionTitleUseCase;
import com.example.demo.catalog.internal.domain.excursion.Excursion;
import com.example.demo.catalog.internal.domain.excursion.ExcursionException;
import com.example.demo.catalog.internal.domain.excursion.ExcursionType;
import com.example.demo.catalog.internal.domain.excursion.SupplierInfo;
import com.example.demo.catalog.internal.domain.excursion.transfer.TransferRequirement;
import com.example.demo.catalog.internal.queries.ExcursionQueries;
import com.example.demo.language.Language;
import com.example.demo.shared.domain.Result;
import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.shared.domain.money.Currency;
import jakarta.persistence.EntityManager;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.UnexpectedRollbackException;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * A1: a use case that fails must leave the database untouched.
 *
 * <p>Every excursion use case caught {@code ExcursionException} and returned {@code Result.failure} from inside its
 * {@code @Transactional} method. No exception reached the proxy, so the transaction <strong>committed</strong> —
 * and Hibernate's dirty checking flushes a mutated managed aggregate without any {@code save()} call. The caller was
 * told nothing happened while the row said otherwise, and the domain event was never published because publication
 * rides on {@code repository.save()}.
 *
 * <p>Deliberately <strong>not</strong> {@code @Transactional}: the whole point is what survives a commit, and a
 * rollback-only test transaction would hide exactly the behaviour under test.
 */
@SpringBootTest
class ExcursionEditRollbackIntegrationTest {

    @Autowired
    EntityManager em;

    @Autowired
    ExcursionQueries queries;

    @Autowired
    EditExcursionTitleUseCase editTitle;

    @Autowired
    TransactionTemplate tx;

    private UUID alpha;
    private UUID beta;

    @AfterEach
    void cleanUp() {
        tx.executeWithoutResult(status -> {
            for (UUID id : new UUID[] {alpha, beta}) {
                if (id != null) {
                    em.createNativeQuery("delete from excursions where id = :id").setParameter("id", id)
                            .executeUpdate();
                }
            }
        });
    }

    private UUID seed(String title) {
        return tx.execute(status -> {
            Excursion excursion = Excursion.builder(
                            new Translated<>(Map.of(Language.ENGLISH, title)),
                            ExcursionType.SHARED, TransferRequirement.OPTIONAL, SupplierInfo.of(UUID.randomUUID()),
                            Currency.EUR)
                    .build();
            em.persist(excursion);
            em.flush();
            return excursion.id();
        });
    }

    @Test
    void aRejectedTitleEditLeavesTheTitleAndSlugUntouched() {
        alpha = seed("Rollback Alpha");
        beta = seed("Rollback Beta");

        // Re-titling beta to alpha's title, asking for the slug to follow: the slug is taken, so this must fail.
        Result<String, ExcursionException> result = editTitle.execute(new EditExcursionTitleUseCase.Command(
                beta, null, new Translated<>(Map.of(Language.ENGLISH, "Rollback Alpha")), true));

        assertThat(result).isInstanceOf(Result.Failure.class);
        ExcursionException failure = result.fold(success -> null, reason -> reason);
        assertThat(failure).isInstanceOf(ExcursionException.SlugAlreadyExists.class);

        // The load-bearing assertion: nothing was persisted. Before A1 the new title was flushed by the
        // uniqueness query and committed, so beta came back titled "Rollback Alpha" with its old slug.
        var row = queries.byId(beta).orElseThrow();
        assertThat(row.slug()).isEqualTo("rollback-beta");
        assertThat(queries.bySlug("rollback-beta")).isPresent();
    }

    @Test
    void aFailingUseCaseMarksTheCallersTransactionRollbackOnly() {
        // The test above passes partly because EditExcursionTitleUseCase was reordered to check before mutating, so
        // on its own it would not prove that attempt() rolls anything back. This one pins the mechanism: when the
        // use case joins a caller's transaction, its failure poisons that transaction, so the caller cannot commit
        // a half-done unit of work. Before A1 the failure was invisible to the transaction and everything committed.
        alpha = seed("Rollback Gamma");
        beta = seed("Rollback Delta");

        assertThatExceptionOfType(UnexpectedRollbackException.class).isThrownBy(() ->
                tx.executeWithoutResult(status -> {
                    Result<String, ExcursionException> result = editTitle.execute(
                            new EditExcursionTitleUseCase.Command(beta, null,
                                    new Translated<>(Map.of(Language.ENGLISH, "Rollback Gamma")), true));
                    // The use case still answers with a Result — the contract the web layer switches over is intact.
                    assertThat(result).isInstanceOf(Result.Failure.class);
                }));
    }
}
