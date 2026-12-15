package com.example.demo.markup;

import com.example.demo.shared.domain.i18n.Translated;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

/**
 * Inbound SPI: how {@code markup} learns the <strong>name</strong> of an excursion one of its rules points at, so
 * the admin list can render "Paradise Island Full-Day Escape" where it holds only a {@code serviceId}. Implemented
 * by {@code catalog}; absent implementations are tolerated (see {@code MarkupQueriesHandler}), in which case the
 * UI falls back to the id.
 *
 * <p><strong>Why markup owns this interface</strong> rather than calling a catalog port directly: {@code catalog}
 * already depends on {@code markup} (it prices through {@link MarkupProvider}), so a markup → catalog import would
 * close a module cycle and fail the modularity gate. Inverting it — markup declares, catalog implements — keeps the
 * one existing edge and is the same shape as catalog's own inbound SPIs ({@code ExcursionRatingSource},
 * {@code SoldSeatsProvider}), which the {@code review} and {@code excursionseats} modules implement.
 *
 * <p>The lookup is deliberately a <strong>batch</strong>: a page of markup rows resolves every title in one call,
 * because the thing this replaced asked the catalog for one whole excursion per row.
 */
public interface ExcursionTitleSource {

    /**
     * The titles of the excursions with these ids, in one call and <em>whatever their publication state</em> — a
     * markup rule may be staged against an excursion that is not live yet, and it must still be nameable. Unknown
     * ids are simply absent; order is unspecified; an empty input yields an empty list.
     */
    List<ExcursionTitle> titlesByIds(Collection<UUID> excursionIds);

    /** One excursion's naming fields: its id, canonical {@code slug} and per-language {@code title}. */
    record ExcursionTitle(UUID excursionId, String slug, Translated<String> title) {
    }
}
