package com.example.demo.catalog.internal.application.usecases.excursion;

import com.example.demo.catalog.internal.domain.excursion.Excursion;
import com.example.demo.catalog.internal.domain.excursion.ExcursionException;
import com.example.demo.catalog.internal.domain.excursion.ExcursionRepository;
import com.example.demo.shared.domain.Result;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.transaction.NoTransactionException;
import org.springframework.transaction.interceptor.TransactionAspectSupport;

/**
 * Base class for excursion write use cases. Holds the {@link ExcursionRepository} and provides the shared
 * load / persist plumbing so concrete use cases only implement their command logic against a loaded aggregate.
 * Failures are always an {@link ExcursionException}.
 *
 * @param <I> the command / input type the use case accepts
 * @param <S> the value returned on success
 *
 * <ul>
 *   <li>{@link #getById(UUID)} / {@link #getBySlug(String)} load the aggregate, or throw
 *       {@link ExcursionException.ExcursionNotFound} when it does not exist;</li>
 *   <li>{@link #save(Excursion)} persists it.</li>
 * </ul>
 */
public abstract class ExcursionUseCase<I, S> {

    private final ExcursionRepository repo;

    protected ExcursionUseCase(ExcursionRepository repo) {
        this.repo = repo;
    }

    /** Run the use case against the given input, returning a success value or an {@link ExcursionException}. */
    public abstract Result<S, ExcursionException> execute(I input);

    /**
     * Run a use-case body, turning an {@link ExcursionException} into a failure {@link Result} <strong>and rolling
     * the transaction back</strong>.
     *
     * <p>The rollback is the point. Returning a failure {@code Result} from inside a {@code @Transactional} method
     * lets the transaction <em>commit</em>, because no exception ever reaches the proxy — and Hibernate's dirty
     * checking does not need a {@code save()} call to flush what the body already mutated on the managed aggregate.
     * That produced the worst kind of bug: the caller is told nothing happened while the database says otherwise,
     * and the domain event registered by the mutation is never published, because publication rides on
     * {@code repository.save()}. Every one of these use cases had that shape.
     *
     * <p>A failing body must therefore leave nothing behind. Bodies signal failure by <strong>throwing</strong>; do
     * not return {@code Result.failure(...)} from inside one, or the rollback is skipped and the bug is back.
     *
     * <p>Marking the transaction rollback-only rather than rethrowing keeps the {@code Result}-returning contract
     * the web layer switches over. The {@link NoTransactionException} guard covers a use case invoked outside a
     * transaction — a unit test, say — where there is simply nothing to roll back.
     */
    protected final Result<S, ExcursionException> attempt(Supplier<Result<S, ExcursionException>> body) {
        try {
            return body.get();
        } catch (ExcursionException failure) {
            try {
                TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();
            } catch (NoTransactionException outsideTransaction) {
                // Nothing to roll back — the caller manages its own boundary, or there is none.
            }
            return Result.failure(failure);
        }
    }

    /** Load the excursion by id, or throw {@link ExcursionException.ExcursionNotFound} if none exists. */
    protected Excursion getById(UUID id) {
        return repo.findById(id)
                .orElseThrow(() -> new ExcursionException.ExcursionNotFound(id));
    }

    /**
     * Route the load by caller kind — the <strong>one</strong> place the wire convention "null requester =
     * admin" is interpreted (A12). Use cases reachable from both portals call this with their command's
     * nullable requester id; everything else should name its intent — {@link #getById} for admin-only paths,
     * {@link #getOwnedBy} for supplier-only ones, where a forgotten id now fails fast instead of silently
     * widening to an unscoped read.
     */
    protected Excursion getForRequester(UUID id, UUID requesterSupplierIdOrNull) {
        return requesterSupplierIdOrNull == null ? getById(id) : getOwnedBy(id, requesterSupplierIdOrNull);
    }

    /**
     * Load the excursion by id and assert it belongs to the given supplier — throwing
     * {@link ExcursionException.ExcursionNotFound} on a mismatch (a 404, so a foreign excursion's existence is
     * not disclosed). The supplier id is <strong>required</strong>: the old null-skips-the-check behaviour was
     * a bypass-by-omission (A12) and now lives, explicitly, only in {@link #getForRequester}.
     */
    protected Excursion getOwnedBy(UUID id, UUID expectedSupplierId) {
        Objects.requireNonNull(expectedSupplierId,
                "supplier scope required — admin callers use getById / getForRequester");
        Excursion excursion = getById(id);
        if (!expectedSupplierId.equals(excursion.supplierId())) {
            throw new ExcursionException.ExcursionNotFound(id);
        }
        return excursion;
    }

    /** Load the excursion by (canonical) slug, or throw {@link ExcursionException.ExcursionNotFound} if none exists. */
    protected Excursion getBySlug(String slug) {
        return repo.findBySlug(slug)
                .orElseThrow(() -> new ExcursionException.ExcursionNotFound(slug));
    }

    /** Whether an excursion with the given (canonical) slug already exists (non-throwing existence check). */
    protected boolean existsBySlug(String slug) {
        return repo.existsBySlug(slug);
    }

    /** Whether an excursion <em>other than</em> {@code excludeId} uses the slug — the re-slug uniqueness check. */
    protected boolean existsBySlugForOther(String slug, UUID excludeId) {
        return repo.existsBySlugAndIdNot(slug, excludeId);
    }

    /** Persist the aggregate and return the saved instance. */
    protected Excursion save(Excursion excursion) {
        return repo.save(excursion);
    }
}