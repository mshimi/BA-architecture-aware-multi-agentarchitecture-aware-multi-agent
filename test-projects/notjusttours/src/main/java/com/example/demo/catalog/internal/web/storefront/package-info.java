/**
 * Catalog web adapters for the <strong>storefront</strong> — the public site where guests browse and price
 * excursions. Five controllers under {@code /api/public/**}, plus the view records and mappers they render
 * through, which live here rather than in {@code web/views} because the public shape is deliberately narrower
 * than the admin one.
 *
 * <ul>
 *   <li>{@link com.example.demo.catalog.internal.web.storefront.LiveExcursionStorefrontController} — the listing
 *       and detail reads off the live projection. Its page size is a fixed {@code LISTING_SIZE} rather than a
 *       client parameter, which is why the public listing cannot be asked for an unbounded page.</li>
 *   <li>{@link com.example.demo.catalog.internal.web.storefront.DestinationsStorefrontController} — the
 *       destinations strip, with its {@code limit} clamped.</li>
 *   <li>{@link com.example.demo.catalog.internal.web.storefront.ExcursionStorefrontPreviewController} — the
 *       authenticated preview of an unpublished excursion.</li>
 *   <li>{@link com.example.demo.catalog.internal.web.storefront.StorefrontTrackingController} and
 *       {@code StorefrontVisitTrackingAdvice} — the view-tracking hooks feeding {@code analytics}.</li>
 * </ul>
 *
 * <p>{@link com.example.demo.catalog.internal.web.storefront.StorefrontMarkup} applies the platform markup here,
 * at the edge: everything below this package deals in supplier NET.
 */
package com.example.demo.catalog.internal.web.storefront;
