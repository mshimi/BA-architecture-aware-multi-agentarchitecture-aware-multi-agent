package com.example.demo.catalog.internal.queries;

import com.example.demo.markup.ExcursionTitleSource;
import com.example.demo.shared.annotations.Queries;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

/**
 * Catalog's implementation of {@code markup}'s inbound {@link ExcursionTitleSource} SPI — the batch id → title
 * lookup a page of markup rules uses to name the excursions it points at. A thin map from the
 * {@link com.example.demo.catalog.internal.queries.views.ExcursionTitleRow} naming projection
 * ({@link ExcursionQueries#titlesByIds}: one {@code id in (…)} statement over three columns) to the SPI's record.
 *
 * <p>The interface lives in {@code markup} rather than here because catalog already depends on markup for
 * pricing — see the SPI's own javadoc. Structurally this is the same arrangement as
 * {@link ExcursionReviewFactsHandler}, which implements a port declared for the other direction.
 *
 * <p>Unlike {@link CachingExcursionCardQueries} this is <strong>not</strong> cached and, deliberately, <strong>not
 * live-filtered</strong>: it is an admin-only read, already a single indexed lookup over a page's worth of primary
 * keys, and a markup staged against a not-yet-published excursion must still show that excursion's name.
 */
@Queries
class ExcursionTitleSourceHandler implements ExcursionTitleSource {

    private final ExcursionQueries queries;

    ExcursionTitleSourceHandler(ExcursionQueries queries) {
        this.queries = queries;
    }

    @Override
    public List<ExcursionTitle> titlesByIds(Collection<UUID> excursionIds) {
        return queries.titlesByIds(excursionIds).stream()
                .map(row -> new ExcursionTitle(row.id(), row.slug(), row.title()))
                .toList();
    }
}
