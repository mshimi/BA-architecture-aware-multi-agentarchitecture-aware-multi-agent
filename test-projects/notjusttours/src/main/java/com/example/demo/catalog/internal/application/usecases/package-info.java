/**
 * Write-side <strong>use cases</strong> for the catalog module — one {@code @UseCase} class per command, almost
 * all of them a single public method.
 *
 * <p>Three sub-packages, split the way the domain is:
 *
 * <ul>
 *   <li>{@code excursion/} — the {@link com.example.demo.catalog.internal.domain.excursion.Excursion} aggregate's
 *       edits, grouped by the part they touch: {@code attributes}, {@code cancellation}, {@code children},
 *       {@code classification}, {@code content}, {@code media}, {@code publication}, {@code register},
 *       {@code transfer}. They share
 *       {@link com.example.demo.catalog.internal.application.usecases.excursion.ExcursionUseCase}, which supplies
 *       the {@code getOwnedBy} supplier-scoping guard (404 semantics, {@code null} owner = admin) and the
 *       run-and-roll-back helper. <strong>Bodies signal failure by throwing</strong>, never by returning a failure
 *       {@code Result} — returning one from inside the transaction would skip the rollback and commit a
 *       half-applied edit.</li>
 *   <li>{@code commercial/} — the commercials writes ({@code bulk}, {@code config}, {@code offer},
 *       {@code pricing}, {@code schedule}, {@code stopsale}) plus the {@code quoting} reads that price a
 *       departure or a booking.</li>
 *   <li>{@code live/} — make-live, take-offline and recalculate for the
 *       {@link com.example.demo.catalog.internal.domain.live.LiveExcursion} projection.</li>
 * </ul>
 */
package com.example.demo.catalog.internal.application.usecases;
