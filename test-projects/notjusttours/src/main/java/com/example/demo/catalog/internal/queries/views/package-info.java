/**
 * Read <strong>view</strong> models for the catalog module — flat, fully-resolved rows returned by the jOOQ query
 * repositories in {@code internal/queries}. They hold primitives, shared value objects and raw cross-module ids;
 * turning those ids into names is the web layer's job ({@code internal/web/views}), which keeps this reader
 * catalog-only.
 *
 * <ul>
 *   <li>Excursion side — {@link com.example.demo.catalog.internal.queries.views.ExcursionRow} (the admin /
 *       supplier listing and detail row) and
 *       {@link com.example.demo.catalog.internal.queries.views.ExcursionStats}.</li>
 *   <li>Live projection — {@link com.example.demo.catalog.internal.queries.views.LiveExcursionRow} and
 *       {@link com.example.demo.catalog.internal.queries.views.LiveExcursionDetail}, plus
 *       {@link com.example.demo.catalog.internal.queries.views.DestinationCount} for the destinations strip.</li>
 *   <li>Commercials — {@link com.example.demo.catalog.internal.queries.views.PriceRow},
 *       {@link com.example.demo.catalog.internal.queries.views.ScheduleRow},
 *       {@link com.example.demo.catalog.internal.queries.views.OfferRow},
 *       {@link com.example.demo.catalog.internal.queries.views.StopSaleRow} and
 *       {@link com.example.demo.catalog.internal.queries.views.ConfigRow}.</li>
 *   <li>History logs — the four {@code *LogRow} records mirroring the aggregates in
 *       {@code internal/domain/logs}.</li>
 * </ul>
 */
package com.example.demo.catalog.internal.queries.views;
