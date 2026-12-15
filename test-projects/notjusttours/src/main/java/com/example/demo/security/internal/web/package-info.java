/**
 * HTTP delivery edge of the {@code security} module: REST controllers under {@code /api/**} that
 * compose the module's own capabilities ({@code TokenService}) with the {@code iam} use cases.
 *
 * <p>The auth endpoints live here rather than in {@code iam} because they span two modules —
 * authentication ({@code iam}) and token issuance ({@code security}). Since {@code security} already
 * depends on {@code iam}, this is the only home that joins them without creating a module cycle.
 */
package com.example.demo.security.internal.web;
