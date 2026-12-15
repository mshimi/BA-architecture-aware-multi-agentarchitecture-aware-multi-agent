/**
 * The {@code excursionref} module: admin-curated reference data excursions are built from — reusable
 * lookups distinct from the (future) {@code catalog} Excursion aggregate itself.
 *
 * <p>Three aggregates, each identified by a {@code UUID}:
 * <ul>
 *   <li>{@link com.example.demo.excursionref.CategoryUseCase Category} — a translatable grouping with a
 *       slug, sort order and an optional cover image (a loose {@code media} reference);</li>
 *   <li>{@link com.example.demo.excursionref.TagUseCase Tag} — an English-only keyword with a slug;</li>
 *   <li>{@link com.example.demo.excursionref.InfoItemUseCase InfoItem} — a reusable translatable phrase of
 *       an {@link com.example.demo.excursionref.InfoType} (inclusion / exclusion / what-to-bring / notice),
 *       the unified "better name" for those four reusable info kinds.</li>
 * </ul>
 *
 * <p>Public API: one write {@code *UseCase} per aggregate; one module-wide read
 * {@link com.example.demo.excursionref.ExcursionRefQueries} reader returning the sealed {@code *View}
 * records ({@code Summary}/{@code Detail}), with search criteria in {@link com.example.demo.excursionref.ExcursionRefSearch};
 * one event per aggregate ({@link com.example.demo.excursionref.ExcursionRefEvent}); and the typed
 * {@link com.example.demo.excursionref.ExcursionRefException}. Everything else (JPA aggregates,
 * repositories, handlers, read repositories) is hidden under {@code internal}.
 */
package com.example.demo.excursionref;
