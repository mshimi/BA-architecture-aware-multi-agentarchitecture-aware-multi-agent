/**
 * The {@code transferref} module: admin-curated <strong>reference data</strong> that standalone transfer
 * services are built from — the transfers counterpart to {@code excursionref}.
 *
 * <p>Three UUID-keyed aggregates, each with a write {@code *UseCase}, a read {@code *View}, its
 * {@code TransferRefEvent} pair and its {@code TransferRefException} variants in this public root, with the
 * JPA aggregates, repositories, handlers and read repositories hidden under {@code internal}:
 *
 * <ul>
 *   <li><strong>{@code Vehicle}</strong> — the cars a supplier drives a transfer with (make / model /
 *       {@link com.example.demo.transferref.VehicleCategory category} / image). The only aggregate with a
 *       supplier surface.</li>
 *   <li><strong>{@code TransferExtra}</strong> — add-ons a transfer can carry (a bicycle, a surfboard, a
 *       child seat): translated content, physical size, a pax value.</li>
 *   <li><strong>{@code TransferReviewPoint}</strong> — the rating topics a completed transfer is reviewed on,
 *       scoped by route via {@link com.example.demo.transferref.RouteRule} (an exact start → target
 *       place-type pair, or the general rule). The {@code review} module resolves them per leg through
 *       {@code TransferRefQueries.transferReviewPointsForRoute}.</li>
 * </ul>
 *
 * <p>Reads go through the single {@link com.example.demo.transferref.TransferRefQueries} facade; the module
 * has no cache, so no eviction listener consumes its own {@code *ContentChanged} events yet.</p>
 *
 * <p>Distinct from the existing excursion-attached transfer logistics in {@code catalog}
 * ({@code AreaTransfer} / {@code TransferPolicy}) — this module is about transfers as a first-class,
 * separately-sellable service.
 */
package com.example.demo.transferref;
