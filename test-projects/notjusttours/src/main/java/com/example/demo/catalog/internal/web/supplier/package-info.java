/**
 * Catalog web adapters for the <strong>supplier</strong> portal — where a partner manages their own excursions.
 * Ten controllers under {@code /api/supplier/**}; the work lives in {@code catalog.internal.application}.
 *
 * <p>The set is deliberately a subset of {@code web/admin}: registration, the editable parts of the aggregate
 * (attributes, cancellation, children, classification, content, media, transfer), the supplier's own listing and
 * the publish-readiness check. <strong>There is no commercials controller here</strong> — price rules, schedules,
 * offers and stop-sales are admin-only. When the first supplier-facing commercials endpoint lands it must load
 * through {@code CommercialsUseCase.getOwnedBy}, which already exists for exactly that moment; the admin
 * controllers key on excursion id alone because the {@code /api/admin/**} role rule is their check.
 *
 * <p><strong>Ownership.</strong> Every controller here passes {@code supplier.supplierId()} into the use case,
 * which resolves it through {@code ExcursionUseCase.getOwnedBy} — a supplier asking for someone else's excursion
 * gets a 404, not a 403, so the portal never confirms that an id exists. The guard is by convention rather than
 * by type: a controller that simply forgot to pass the id would read as an admin call, so new controllers in this
 * package must be checked for it.
 */
package com.example.demo.catalog.internal.web.supplier;
