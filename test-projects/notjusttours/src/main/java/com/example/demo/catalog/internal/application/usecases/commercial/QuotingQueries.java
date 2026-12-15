package com.example.demo.catalog.internal.application.usecases.commercial;

import com.example.demo.catalog.internal.domain.commercials.ExcursionCommercialsRepository;
import com.example.demo.catalog.internal.domain.commercials.Quoting;
import java.util.Optional;
import java.util.UUID;

/**
 * Base class for commercials <strong>read</strong> (quoting) use cases — the storefront-facing counterpart of
 * {@link CommercialsUseCase}. It loads the <em>cached</em> commercials for an excursion as the narrow
 * {@link Quoting} view and hands it to the concrete query; there is no fresh-for-edit load, no persistence and no
 * event publishing, and — via {@link Quoting} — no access to the editing API, since quoting only calculates.
 *
 * @param <I> the query / input type
 * @param <S> the value returned
 */
public abstract class QuotingQueries<I, S> {

    private final ExcursionCommercialsRepository commercials;

    protected QuotingQueries(ExcursionCommercialsRepository commercials) {
        this.commercials = commercials;
    }

    /** Run the query against the given input. */
    public abstract S execute(I input);

    /** Load the excursion's (cached) commercials as its {@link Quoting} view, or empty if the excursion has none. */
    protected Optional<Quoting> load(UUID excursionId) {
        return commercials.findById(excursionId).map(commercial -> commercial);
    }

    /** Load the excursion's (cached) commercials by (canonical) slug as its {@link Quoting} view, or empty. */
    protected Optional<Quoting> loadBySlug(String slug) {
        return commercials.findBySlug(slug).map(commercial -> commercial);
    }
}