/**
 * Catalog web adapters for the <strong>admin</strong> platform — the back-office that manages excursions and
 * their commercials. 21 controllers under {@code /api/admin/**}; the work itself lives in
 * {@code catalog.internal.application} and {@code catalog.internal.queries}, and this package only adapts HTTP to
 * it.
 *
 * <p>Roughly three groups:
 *
 * <ul>
 *   <li><strong>Excursion editing</strong> — registration plus one controller per part of the aggregate
 *       (attributes, cancellation, children, classification, content, media, transfer, publication), mirroring
 *       the use-case packages one for one.</li>
 *   <li><strong>Commercials</strong> — price rules, schedules, offers, stop-sales and per-excursion config, with
 *       bulk and Excel import/export variants, and {@code QuotingAdminController} for pricing previews.</li>
 *   <li><strong>Operations</strong> — the live-projection listing and the immutable history logs.</li>
 * </ul>
 *
 * <p>Admin controllers are gated by path rules rather than an ownership guard: unlike the supplier package they
 * pass no owner id, so every one of them can reach any excursion by design.
 */
package com.example.demo.catalog.internal.web.admin;
