/**
 * The {@code transfers} module: the standalone <strong>transfer service</strong> product — a first-class,
 * separately-sellable transfer (e.g. airport ↔ hotel, point-to-point), the transfers counterpart to the
 * {@code catalog} Excursion.
 *
 * <p>Fully built: the {@code SupplierTransfer} aggregate with its trips, pricing and cancellation policy
 * ({@code internal/domain}), the admin/supplier write use cases and the {@code TransferLiveRecompute}
 * projection maintenance ({@code internal/application}), the {@code transfer_lives} storefront projection
 * and read models ({@code internal/queries}), and the admin/supplier/storefront controllers
 * ({@code internal/web}). It references {@code transferref} for reference data, {@code geography} for
 * locations, {@code supplier} for the operator ({@code ServiceType.TRANSFERS}), and the shared money / i18n
 * kernels — mirroring how {@code catalog} composes its dependencies. (This javadoc long claimed
 * "scaffolding only" while all of that shipped — corrected 2026-09-05, finding CC-8.)
 *
 * <p>Distinct from the excursion-attached transfer logistics already in {@code catalog}
 * ({@code AreaTransfer} / {@code TransferPolicy} — pickup for an excursion): this module owns transfers sold
 * on their own.
 */
package com.example.demo.transfers;
