/**
 * The {@code admin} module — the platform's own staff: who administers it, and what each of them may do.
 *
 * <p>Its aggregate is the {@code Admin}, the mirror image of the {@code customer} module's profile: <strong>1:1
 * with an {@code iam} account and keyed by its id</strong>. {@code iam} stays the source of truth for identity,
 * role and sign-in — the {@code ROLE_ADMIN} an account holds is what opens {@code /api/admin/**}; this module's
 * record is what says which permission-gated slices of it open too, and who granted that. The record is
 * provisioned from iam's events (an ADMIN account registered, a role changed) and, ahead of them, by the module's
 * own use cases when an admin invites a colleague or promotes a customer — so both paths agree and neither races.
 *
 * <p>Permissions ({@link com.example.demo.admin.AdminPermission}) are real: the security layer reads an admin's
 * codes through the {@code shared.web.AdminPermissionSource} port this module implements, mints them into the
 * token as {@code PERM_<code>} authorities beside {@code ROLE_ADMIN}, and reports them on {@code /api/me}. A grant
 * or a revocation ends the admin's sessions, so the next sign-in carries the new set. Today one permission is
 * enforced — {@code MANAGE_ADMINS}, on the admin-management endpoints; the rest are grantable and shown, and each
 * area's own security rule opens the day that area is gated.
 *
 * <p>Public API: {@link com.example.demo.admin.AdminPermission} (the codes with their wording) and the
 * {@link com.example.demo.admin.AdminEvent} family (ids only). Everything else — the aggregate, the use cases
 * (invite / promote / set permissions / revoke), the provisioning listener, the boot-time backfill for admins
 * that predate the module, the list queries and the {@code /api/admin/admins} controller — is under
 * {@code internal}. Nothing outside the module depends on it; it depends on {@code iam} (accounts, roles,
 * sessions), {@code security} (the calling admin), {@code shared} — and, for the audit trail's listeners
 * only, on the event families of {@code finance}, {@code credit} and {@code fulfilment} (one-way; none of
 * them imports admin back).
 *
 * <p>Since 2026-09-06 also here: the audit trail of privileged actions ({@code internal/domain/auditlog} +
 * the listeners under {@code internal/application/auditlog}) — see {@code docs/features/audit-log.md} at the
 * repository root; {@code docs/audit-log-design.md} stays as the 2026-07 origin note.
 */
package com.example.demo.admin;
