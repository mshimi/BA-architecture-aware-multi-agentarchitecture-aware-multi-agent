/**
 * The {@code supplier} module: partner companies that provide services (excursions, safari trips,
 * transfers) on the platform.
 *
 * <p>A single {@link com.example.demo.supplier.internal.domain.supplier.Supplier} aggregate (identified by
 * a {@code UUID}, with a unique slug derived from the company name) carries the required company profile,
 * optional company details, the offered {@link com.example.demo.supplier.ServiceType services}, and the
 * per-currency payout accounts. Two independent axes describe a supplier: the operational
 * {@link com.example.demo.supplier.SupplierStatus} lifecycle (draft → active → suspended / deactivated) and
 * the admin {@code validated} flag (a supplier needs ≥1 service to be validated and may not drop its last
 * service while validated). The {@link com.example.demo.supplier.SignupFlow} records how it was created and
 * never changes.
 *
 * <p>Public API: the read {@link com.example.demo.supplier.SupplierQueries} (used by {@code iam} to gate
 * promoting a user to the {@code SUPPLIER} role); the enums; one event type per change
 * ({@link com.example.demo.supplier.SupplierEvent}); and the typed
 * {@link com.example.demo.supplier.SupplierException}. The JPA aggregate, repositories and handlers are
 * hidden under {@code internal}.
 */
package com.example.demo.supplier;
