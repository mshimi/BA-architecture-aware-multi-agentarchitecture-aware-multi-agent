package com.example.demo.catalog.internal.queries;

import com.example.demo.catalog.internal.queries.inputs.LiveExcursionSearch;
import com.example.demo.catalog.internal.queries.inputs.LiveExcursionSort;
import com.example.demo.catalog.internal.queries.inputs.LocationContext;
import com.example.demo.catalog.internal.queries.views.DestinationCount;
import com.example.demo.catalog.internal.queries.views.LiveExcursionDetail;
import com.example.demo.catalog.internal.queries.views.SitemapExcursion;
import com.example.demo.shared.annotations.Queries;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/**
 * Read side for the catalog's live-excursions projection (the publicly sellable storefront cards). Returns the
 * queries-layer {@link LiveExcursionDetail} views built by {@link LiveExcursionViewJooqRepository}, same as the
 * other catalog read facades ({@code ExcursionQueries}, {@code CommercialsQueries}).
 *
 * <p>Five reads: a card by {@link #getBySlug slug} or by {@link #getByExcursionId excursion id}, the
 * filtered/sorted {@link #getPaginated} listing in two overloads (with and without a
 * {@link com.example.demo.catalog.internal.queries.inputs.LocationContext}), and {@link #destinations} for the
 * destinations strip.
 */
@Queries
public class LiveExcursionQueries {

    private final LiveExcursionViewJooqRepository repository;

    LiveExcursionQueries(LiveExcursionViewJooqRepository repository) {
        this.repository = repository;
    }

    /**
     * The live storefront detail for a {@code slug} — the whole excursion row plus its live projection
     * ({@link LiveExcursionDetail}) — or empty if none is live under it.
     */
    public Optional<LiveExcursionDetail> getBySlug(String slug) {
        return repository.findViewBySlug(slug);
    }

    /**
     * The live storefront detail for an {@code excursionId} — the whole excursion row plus its live projection
     * ({@link LiveExcursionDetail}) — or empty if the excursion is not currently live. Filters to the single
     * {@link com.example.demo.catalog.internal.domain.live.State#LIVE} row (an excursion can have many
     * {@code REMOVED} history rows beside at most one live).
     */
    public Optional<LiveExcursionDetail> getByExcursionId(UUID excursionId) {
        return repository.findViewByExcursionId(excursionId);
    }

    /**
     * A page of the live storefront cards ({@link LiveExcursionDetail} — whole excursion row + live projection)
     * matching the {@link LiveExcursionSearch} filters, ordered by {@code sort} ({@link LiveExcursionSort#empty()}
     * for the default order) and paged by {@code pageable}.
     */
    public Page<LiveExcursionDetail> getPaginated(LiveExcursionSearch search, LiveExcursionSort sort,
            Pageable pageable) {
        return repository.searchViews(search, sort, null, pageable);
    }

    /**
     * As {@link #getPaginated(LiveExcursionSearch, LiveExcursionSort, Pageable)}, but relevance-ranked to the
     * visitor's {@link LocationContext}: excursions with a transfer from their hotel area lead, then their own
     * city, then a nearby city, with {@code sort} (e.g. booking count for a top-sellers rail) breaking ties. A
     * {@code null} {@code context} behaves exactly like the un-personalized overload.
     */
    public Page<LiveExcursionDetail> getPaginated(LiveExcursionSearch search, LiveExcursionSort sort,
            LocationContext context, Pageable pageable) {
        return repository.searchViews(search, sort, context, pageable);
    }

    /**
     * The homepage destinations — cities with the most currently-live excursions, most first, capped at
     * {@code limit}. Returns raw {@link DestinationCount} aggregates (city id + live count); the caller enriches
     * each city with its name / country / cover image from the geography module.
     */
    public List<DestinationCount> destinations(int limit) {
        return repository.destinationsByCity(limit);
    }

    public List<SitemapExcursion> sitemapExcursions() {
        return repository.sitemapExcursions();
    }

    /** Stable destination membership is independent of current inventory and homepage ranking. */
    public List<DestinationCount> destinationDirectory() {
        return repository.destinationDirectory();
    }
}
