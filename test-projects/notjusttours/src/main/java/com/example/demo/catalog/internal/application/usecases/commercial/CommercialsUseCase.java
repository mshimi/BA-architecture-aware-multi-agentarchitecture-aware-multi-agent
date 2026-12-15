package com.example.demo.catalog.internal.application.usecases.commercial;

import com.example.demo.catalog.CommercialsEvent;
import com.example.demo.catalog.internal.domain.commercials.CommercialsException;
import com.example.demo.catalog.internal.domain.commercials.ExcursionCommercials;
import com.example.demo.catalog.internal.domain.commercials.ExcursionCommercialsRepository;
import com.example.demo.shared.domain.Result;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;

/**
 * Base class for commercials write use cases. Holds the {@link ExcursionCommercialsRepository} and provides the
 * shared load / persist plumbing so concrete use cases only implement their command logic against a loaded
 * {@link ExcursionCommercials} aggregate. Failures are always a {@link CommercialsException}.
 *
 * <p>The commercials-side counterpart of
 * {@link com.example.demo.catalog.internal.application.usecases.excursion.ExcursionUseCase}. It is kept separate
 * because the commercials aggregate is assembled and mutated independently of the {@code Excursion} aggregate.
 *
 * @param <I> the command / input type the use case accepts
 * @param <S> the value returned on success
 *
 * <ul>
 *   <li>{@link #getById(UUID)} loads a fresh (uncached) aggregate safe to mutate, or throws
 *       {@link CommercialsException.CommercialsNotFound} when the excursion does not exist;</li>
 *   <li>{@link #save(ExcursionCommercials)} writes its parts back and publishes {@link CommercialsEvent.Changed}
 *       so the storefront cache (and any future listener) invalidates the affected excursion.</li>
 * </ul>
 *
 * <p><strong>Supplier scoping.</strong> {@link #getOwnedBy(UUID, UUID)} is the commercials counterpart of
 * {@code ExcursionUseCase.getOwnedBy} — same 404-not-403 semantics, so a foreign excursion's existence is never
 * disclosed. Every commercials write is currently reachable only through {@code web/admin/*AdminController}, where
 * the {@code /api/admin/**} role rule is the check, so today's commands are keyed by excursion id alone and load
 * through {@link #getById(UUID)}. The guard exists ahead of the first supplier-facing commercials endpoint
 * precisely because that is when its absence would become a cross-tenant write (CC-1); an earlier version of this
 * banner said the guard was blocked on the domain exposing the supplier, which had stopped being true.
 */
public abstract class CommercialsUseCase<I, S> {

    private final ExcursionCommercialsRepository repo;
    private final ApplicationEventPublisher events;

    protected CommercialsUseCase(ExcursionCommercialsRepository repo, ApplicationEventPublisher events) {
        this.repo = repo;
        this.events = events;
    }

    /** Run the use case against the given input, returning a success value or a {@link CommercialsException}. */
    public abstract Result<S, CommercialsException> execute(I input);

    /**
     * Load the commercials for editing — a fresh, uncached instance (see
     * {@link ExcursionCommercialsRepository#findByIdForEdit}) so the command mutates its own copy, not a shared
     * cached one. Throws {@link CommercialsException.CommercialsNotFound} if the excursion does not exist.
     */
    protected ExcursionCommercials getById(UUID excursionId) {
        return repo.findByIdForEdit(excursionId)
                .orElseThrow(() -> new CommercialsException.CommercialsNotFound(excursionId));
    }

    /**
     * Route the load by caller kind — the commercials twin of {@code ExcursionUseCase.getForRequester}, the one
     * place the wire convention "null requester = admin" is interpreted (A12).
     */
    protected ExcursionCommercials getForRequester(UUID excursionId, UUID requesterSupplierIdOrNull) {
        return requesterSupplierIdOrNull == null ? getById(excursionId)
                : getOwnedBy(excursionId, requesterSupplierIdOrNull);
    }

    /**
     * Load the commercials for editing, scoped to the requesting supplier: the id is <strong>required</strong>
     * and must match the excursion's owner or the load fails as
     * {@link CommercialsException.CommercialsNotFound} — <em>not</em> a 403, so a supplier cannot probe which
     * excursion ids exist. The old null-skips-the-check behaviour (A12's bypass-by-omission) now lives only,
     * explicitly, in {@link #getForRequester}; mirrors {@code ExcursionUseCase.getOwnedBy} exactly.
     */
    protected ExcursionCommercials getOwnedBy(UUID excursionId, UUID requesterSupplierId) {
        java.util.Objects.requireNonNull(requesterSupplierId,
                "supplier scope required — admin callers use getById / getForRequester");
        ExcursionCommercials commercials = getById(excursionId);
        if (!requesterSupplierId.equals(commercials.supplierId())) {
            throw new CommercialsException.CommercialsNotFound(excursionId);
        }
        return commercials;
    }

    /**
     * Persist the aggregate (writing each of its parts back), publish {@link CommercialsEvent.Changed} so caches
     * invalidate the excursion, and return the saved instance.
     */
    protected ExcursionCommercials save(ExcursionCommercials commercials) {
        ExcursionCommercials saved = repo.save(commercials);
        events.publishEvent(new CommercialsEvent.Changed(saved.excursionId()));
        return saved;
    }
}