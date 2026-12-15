/**
 * The catalog's <strong>admin and supplier</strong> presentation views and the mappers that assemble them —
 * {@link com.example.demo.catalog.internal.web.views.ExcursionView} and its per-portal shapes, the commercials
 * views ({@code PriceView}, {@code ScheduleView}, {@code OfferView}, {@code StopSaleView},
 * {@code ExcursionConfigView}), the quoting views ({@code BookingQuoteView}, {@code CheapestRateView},
 * {@code RateCalendarView}) and {@code PublishReadinessResponse}. The public storefront's own, narrower views
 * live in {@code internal/web/storefront} instead.
 *
 * <p>The catalog read side ({@code internal/queries}) returns
 * the catalog-only {@link com.example.demo.catalog.internal.queries.views.ExcursionRow} with raw cross-module ids;
 * {@link com.example.demo.catalog.internal.web.views.ExcursionViewMapper} enriches those ids into names by calling
 * the owning modules' <em>published</em> query APIs ({@link com.example.demo.supplier.SupplierQueries},
 * {@link com.example.demo.excursionref.ExcursionRefQueries}) — never via cross-module DB joins — and fills the
 * summary/detail × admin/supplier slice via {@code summaryFor…} / {@code detailsFor…} factories. Keeping
 * enrichment here (not in {@code internal/queries}) preserves the catalog reader as catalog-only, so it stays
 * splittable into a separate service later.
 */
package com.example.demo.catalog.internal.web.views;
