package com.example.demo.catalog.internal.queries;

import com.example.demo.catalog.internal.queries.inputs.ExcursionSearch;
import com.example.demo.catalog.internal.queries.views.ExcursionRow;
import com.example.demo.catalog.internal.queries.views.ExcursionStats;
import com.example.demo.catalog.internal.queries.views.ExcursionTitleRow;
import com.example.demo.shared.annotations.Queries;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/**
 * Read side for excursions. Returns {@link ExcursionRow} views built from the aggregate row (see
 * {@link ExcursionViewJooqRepository}); takes {@code queries.inputs} types for searches.
 */
@Queries
public class ExcursionQueries {

    private final ExcursionViewJooqRepository repository;

    ExcursionQueries(ExcursionViewJooqRepository repository) {
        this.repository = repository;
    }

    /** The full excursion row by id, or empty if none exists. */
    public Optional<ExcursionRow> byId(UUID id) {
        return repository.findViewById(id);
    }

    /** The full excursion row by (canonical) slug, or empty if none exists. */
    public Optional<ExcursionRow> bySlug(String slug) {
        return repository.findViewBySlug(slug);
    }

    /**
     * A page of full excursion rows matching the {@link ExcursionSearch} filters, ordered / paged by
     * {@code pageable}. Free text IS applied: the search's {@code title} (any translation value) and
     * {@code supplierName} terms are OR-combined when both are set (see the repository's {@code textMatch}).
     */
    public Page<ExcursionRow> getPaginated(ExcursionSearch search, Pageable pageable) {
        return repository.searchViews(
                search,
                pageable);
    }

    /**
     * The naming rows ({@code id}, slug, title) for a set of excursion ids, in one query and whatever their
     * publication state — the read behind the {@code ExcursionTitleQueries} port. Unknown ids are absent.
     */
    public List<ExcursionTitleRow> titlesByIds(Collection<UUID> ids) {
        return repository.findTitlesByIds(ids);
    }

    /**
     * Aggregate catalog overview (totals + per-status / type / transfer breakdowns) for a dashboard. Scoped to
     * one {@code supplierId}, or {@code null} for the whole catalog (the admin dashboard).
     */
    public ExcursionStats stats(UUID supplierId) {
        return repository.stats(supplierId);
    }
}