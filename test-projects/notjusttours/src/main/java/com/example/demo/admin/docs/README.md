# admin — the module

_Rewritten 2026-08-17, when the module gained its first code. The 2026-07-25 review of the empty scaffolding
("implement or delete") is answered: implemented._

## Purpose

Who administers the platform, and what each administrator may do. The `Admin` aggregate is 1:1 with an `iam`
account (same id); `iam` owns identity, role and sign-in, this module owns the **permissions** and the record of
who granted / revoked what. Permissions are enforced through the token: `security` reads them at sign-in via the
`shared.web.AdminPermissionSource` port, mints `PERM_<code>` authorities beside `ROLE_ADMIN`, and the path rule
`/api/admin/admins/**` demands `PERM_MANAGE_ADMINS`. Only that one is enforced today; the other eleven codes are
grantable and shown, ready for each area's own rule.

## Layout

```
admin/
├─ package-info.java
├─ AdminPermission.java          public enum — 12 codes, each with label + description
├─ AdminEvent.java               sealed: AdminProvisioned / AdminPermissionsChanged / AdminRevoked (ids only)
├─ docs/README.md, docs/audit-log-design.md (the AuditLog's 2026-07 origin note; built 2026-09-06)
└─ internal/
   ├─ domain/admin/    Admin (aggregate: user_id pk, @Version, email/displayName copies, status ACTIVE|REVOKED,
   │                   permissions as jsonb Set<AdminPermission>, created/updated/revoked audit), AdminStatus,
   │                   AdminRepository (save / findById / countActiveWith), AdminException (sealed)
   ├─ infrastructure/  AdminJpaRepository (native jsonb @> count) + AdminRepositoryAdapter
   ├─ application/     InviteAdminUseCase, PromoteCustomerToAdminUseCase, SetAdminPermissionsUseCase,
   │                   RevokeAdminUseCase, AdminProvisioningListener (iam events), AdminBackfillRunner (boot)
   ├─ queries/         AdminAccountQueries (@Queries: search / byId), AdminSearch, AdminReadRepository (JPQL),
   │                   AdminPermissionSourceAdapter (the shared.web port), views/AdminRow
   └─ web/             AdminAccountsController (/api/admin/admins), AdminExceptionAdvice, AdminViewMapper,
                       inputs/*, views/AdminView
```

Dependencies: `admin → iam, security, shared`. Nothing depends on `admin`; `security` reaches it only through
the `shared.web.AdminPermissionSource` port (the `SupplierAccessGate` pattern), which is what keeps the graph
acyclic even though the admin controller uses `security`'s `@CurrentAdmin`.

## Endpoints (`/api/admin/admins`, ROLE_ADMIN + PERM_MANAGE_ADMINS)

| Method | Path | Body → Result |
|---|---|---|
| GET | `/` | `?query&status&sort&page&size` → `Page<AdminSummary>` |
| GET | `/permissions` | → `[{code,label,description}]` (the catalogue) |
| GET | `/{id}` | → `AdminDetailsView` (full catalogue with `granted` flags, `self`) · 404 |
| POST | `/` | `{email, firstName, lastName?, permissions[]}` → 201 `{id}` · 409 EmailAlreadyRegistered |
| POST | `/promote` | `{customerId, permissions[]}` → 201 `{id}` · 409 AlreadyAdmin · 422 NotACustomer · 404 UserNotFound |
| PUT | `/{id}/permissions` | `{permissions[]}` → 204 · 409 AdminRevoked / LastManagingAdmin |
| DELETE | `/{id}` | → 204 (revoke: account demoted to CUSTOMER, record kept as REVOKED) · 409 CannotRevokeSelf / LastManagingAdmin |

Problem codes are the failure's simple class name (`shared.web.ApiProblem`). An unknown permission code in a
body is a 400 from the shared advice. CSRF as everywhere under `/api/admin/**`.

## Decisions

- **Invite = no password.** `iam.AdminAccountUseCase.Invite` creates the ADMIN account with a null hash and, in
  the same transaction, requests a password reset — the invitee's "set your password" mail rides the existing
  PASSWORD_RESET flow (1h token). A dedicated ADMIN_INVITE mail with a longer token is a follow-up.
- **Revoke = demote to CUSTOMER** (`ChangeUserRoleUseCase.DemoteToCustomer`, new), never suspend: a promoted
  customer keeps their bookings and sign-in. The `admins` row stays, `REVOKED`, permissions kept for the record;
  a second promotion re-instates the same row.
- **Permissions in the token, refreshed by ending sessions.** Grant / revoke / demote call
  `SessionRevocation.endAllSessions`; `SessionRevocationValidator` then refuses the old tokens, and the next
  sign-in mints the new `PERM_*` set. No per-request DB lookup.
- **Two invariants live in the use cases**, not the aggregate (they need the actor or a cross-row count): no
  self-revoke; the last ACTIVE `MANAGE_ADMINS` holder can neither be revoked nor stripped of it. Known gap: two
  operators removing the last two holders in the same instant can both pass the count — a transaction-scoped
  advisory lock is the one-line hardening if it ever matters.
- **Bootstrap gets everything.** An ADMIN account registered outside the use cases (the `app.seed.admin.*`
  seeder) is provisioned by the listener with all twelve permissions; ADMIN accounts that predate the module are
  backfilled with all twelve at boot (`AdminBackfillRunner`, idempotent). Those admins had full power under
  role-only authorization, and one of them must hold `MANAGE_ADMINS` or nobody could grant it. The use cases write
  their record synchronously before the event arrives, so a curated set is never overridden.
- **Dev profile:** `app.dev.inject-auth=admin` mints every `PERM_*` code (the dev admin has no `users` row and
  therefore no grants to resolve). It is absent from the admin list, never "self", and not counted for the
  lockout — a token from thin air, by design.
- **jsonb, not a child table**, for the permission set (`Excursion.guideLanguages` precedent): one row per admin,
  atomic replace, no second fetch for the list; the lockout count is one native `@>` query.
- iam's A6 (`promoteFromCustomer` → 500) is fixed on the way: `ChangeUserRoleHandler` answers a typed
  `RoleChangeNotAllowed` (422) for the wrong current role.

## Console (frontend repo, `src/modules/admin`)

Nav band **Access › Admins** (`/admin/admins`, hidden for admins without `MANAGE_ADMINS` — the sidebar and the
command palette honour a `requires` code read from `SessionResponse.permissions`; the backend is the real gate).
List (search / status / sort), record with the permission switch-list editor (whole-set PUT, "Save ends their
sessions" hint, last-manager warning), revoke via inline confirm, invite dialog (`?new=1` from ⌘K "Invite admin"),
promote-customer dialog, and an "Admin access" card on the customer record (mounted lazily; its mutation lives in
`modules/admin`, `customer/api` stays read-only).

## Follow-ups

- ADMIN_INVITE mail kind + longer-lived token; today the invitee gets the reset mail's wording.
- A permission filter on the list (needs jsonb SQL; the console filters client-side on each row's codes).
- A demoted *invited* admin becomes a CUSTOMER without a `CustomerProfile` (customer only listens to
  `UserRegistered`); acceptable, but a `UserRoleChanged(CUSTOMER)` provisioning in customer would close it.
- Gate the other areas: each is a one-line `hasAuthority(AdminPermissionSource.authority("<CODE>"))` in the
  owning module's security rule, ahead of the generic `/api/admin/**` line.
- ~~The AuditLog~~ — built 2026-09-06 (`docs/features/audit-log.md` at the repository root): `AuditEntry` under `internal/domain/auditlog`, per-source listeners, V18, `GET /api/admin/audit` behind `VIEW_AUDIT_LOG`.
