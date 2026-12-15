# supplier — Module Improvement Review

_Reviewed 2026-07-25 at commit 1c656a4 (working tree) · 27 files reviewed (24 main + 3 test) · docs-only review, no code changed_
_Scope: `supplier/**` (root API, internal/{application, domain, infrastructure, queries, web}) plus verification reads of the cross-module consumers: catalog/transfers `SupplierGateway`s and deactivation listeners, iam `ChangeUserRoleHandler` / `UserRoleChangedListener`, booking `SupplierBookingController`, promocode `PromoCodeHandler`._

## Purpose

The partner-company registry. One `Supplier` aggregate (UUID id, unique slug derived from the company name) carries the required `CompanyProfile`, optional `CompanyDetails`, per-currency `PayoutDetails`, the offered `ServiceType`s, and two independent axes: the operational `SupplierStatus` lifecycle and the admin `validated` flag. Written only via the admin API (`/api/admin/suppliers`); read by iam (role-promotion gate), catalog and transfers (gateways: provider gate + name/logo blocks), promocode (typo guard). Publishes one small `SupplierEvent` per change; catalog and transfers listen to `Suspended`/`Deactivated`/`ServiceRemoved` to unpublish excursions / stand down transfers. The `supplierId` in supplier JWTs points at this aggregate.

## Current-state map

```
supplier/
├─ SupplierUseCase (single write interface + command records)   SupplierQueries / SupplierSearch / SupplierView (sealed)
├─ SupplierEvent (sealed, id-only payloads)  SupplierException (sealed typed exceptions)  3 enums  package-info ✓
└─ internal/
   ├─ application/    SupplierHandler (@UseCase, concrete-class style) + SupplierLogos (media flow helper)
   ├─ domain/         Slugs; supplier/ Supplier aggregate + CompanyProfile/CompanyDetails/Address/PayoutDetails
   │                  (@Embeddable records, validate-on-construct) + plain SupplierRepository port
   ├─ infrastructure/ JPA adapter (package-private repo + @Repository adapter)
   ├─ queries/        SupplierQueriesHandler — findAll + in-memory filter/sort/page (no cache), documented choice
   └─ web/            SupplierAdminController (/api/admin/suppliers only — no supplier-audience package exists)
```
Tests: 3 classes (aggregate unit, `@ApplicationModuleTest` round-trip, `@SpringBootTest` controller). No `/api/supplier/**` self-service endpoint anywhere in the repo exposes the supplier's own profile.

## Top priorities

_Status 2026-08-04: F1, F3, F4, F5, F7, F8, F9 fixed. Open: F2 (product decision — finish or delete self-registration) and F6 (needs key management)._

1. ✅ **F5 [MED]** Deactivating/suspending a supplier revokes nothing user-facing — the documented `Deactivated` → iam contract is unimplemented, so supplier users keep portal access indefinitely.
2. ✅ **F1 [MED]** Profile updates emit no event, so the company name denormalized into transfers' `TransferLive` snapshots goes permanently stale.
3. ✅ **F7 [MED]** Every list-shaped read does `findAll` with two EAGER `@ElementCollection`s → 1+2N queries per admin list/selectable/batch-summary call.
4. **F2 [MED]** The self-registration flow is unreachable scaffolding: `SELF_REGISTRATION`, `DRAFT` and `ownerEmail` have no code path, and user↔supplier linking is entirely manual (iam `UserRoleChangedListener` TODO).
5. **F6 [MED]** Payout IBANs are stored plaintext with no audit trail for payout changes (app-side masking is otherwise consistent).

## What's already good

- The aggregate is the real thing: invariants live in `Supplier` (`validate` needs ≥1 service, last-service guard, suspension-note rule, one-payout-per-currency replace), every mutation registers a small id-only event honoring the modulith `event_publication` 255-char limit, and the sealed `SupplierException` maps cleanly to 404/409/422 in the controller (`SupplierAdminController.java:178-194`).
- The downstream deactivation contract checks out end-to-end: catalog's `SupplierDeactivationListener` and transfers' `TransfersSupplierDeactivationListener` consume exactly `Suspended`, `Deactivated` and `ServiceRemoved(service-filtered)` — the storefront cannot keep selling for a switched-off supplier.
- IBAN discipline: `PayoutDetails` normalises and structurally validates on construction and both view shapes expose only `ibanMasked()` (`SupplierView.PayoutView`, `SupplierQueriesHandler.toDetail`); event payloads carry only currency codes, never account data.
- The controller exceeds the CC-2 baseline: it maps `MethodArgumentNotValidException` to a structured 400 (`SupplierAdminController.java:196-201`) and the read handler clamps page size to 1..100 (`SupplierQueriesHandler.java:103`), defusing CC-3 locally.
- `package-info.java` is accurate against the code (two-axes model, iam gating via `SupplierQueries`, hidden internals) — a rarity per CC-8.

## Findings

### Logic & correctness

#### ✅ F1 [MED] Profile updates are event-less, so denormalized supplier names downstream never resync

> **Fixed 2026-08-04** — `SupplierEvent.ProfileUpdated` added and registered in `Supplier.updateProfile`; transfers' `TransferLiveReferenceRefreshListener` consumes it via the new `TransferLiveRecompute.recomputeForSupplier`, refreshing the denormalized `supplierName` on all of the supplier's live rows.
- **Where:** `supplier/internal/domain/supplier/Supplier.java:172-177` ("Profile / details (state-only; no event)"); consumer evidence: `transfers/internal/application/live/TransferLiveFactory.java:88-89` copies `companyName` into `TransferLiveSnapshot.supplierName`, which is persisted on the live read model
- **Problem:** An admin renaming a supplier (or fixing its reservation email/phone shown on catalog detail pages via `catalog SupplierGateway.SupplierDetailInfo`) produces no `SupplierEvent`, so nothing downstream can know to refresh. Transfers' live snapshots only recompute on transfer-side changes — the storefront keeps showing the old company name indefinitely. Catalog resolves names live through the gateway today, but any consumer that snapshots (transfers now, others later) silently drifts.
- **Fix:** Add a `SupplierEvent.ProfileUpdated(UUID supplierId, Instant occurredAt)` (id-only, within the payload limit), register it in `Supplier.updateProfile`, and note in the event Javadoc that consumers holding denormalized supplier fields must refresh on it. (Transfers-side recompute is that module's change — see Notes.)
- **Effort:** S (module-side; M with the first consumer wired)

#### F2 [MED] Self-registration is unreachable scaffolding and user↔supplier provisioning is fully manual
- **Where:** `supplier/SignupFlow.java:12` (`SELF_REGISTRATION`), `supplier/internal/domain/supplier/Supplier.java:105` (DRAFT branch), `supplier/internal/application/SupplierHandler.java:38` (the only production `Supplier.register` call — hardcoded `ADMIN_CREATED`); `CompanyProfile.java:13-15` (`ownerEmail` "captured for self-registration"); iam side: `iam/internal/application/UserRoleChangedListener.java:14-18` (TODO stub)
- **Problem:** No endpoint or use case creates a `SELF_REGISTRATION`/`DRAFT` supplier (`SupplierUseCase.java:16-18` explicitly excludes it), `ownerEmail` is stored but never consumed, and promotion to `SUPPLIER` never provisions anything (the iam listener is a TODO). Concrete failure path today: the dangerous dangling state is not "role without profile" — `iam/internal/application/ChangeUserRoleHandler.java:46-51` fails closed unless the supplier exists and is ACTIVE — it is the reverse: an admin registers a supplier with an `ownerEmail`, and no user is ever created, linked, or invited; the partner can only be onboarded by an admin manually creating the user and re-typing the supplier UUID into the role-change call. A typo there passes validation as long as it hits *some* active supplier, silently attaching the user to the wrong company (no cross-check against `ownerEmail`).
- **Fix:** Either delete the scaffolding (drop `SELF_REGISTRATION`, `DRAFT`, `ownerEmail`, fix `package-info`/`SupplierStatus` Javadoc) or finish the loop: on `SupplierEvent.Registered` with an `ownerEmail`, have iam create/invite the user and link `supplierId` (the TODO listener is the natural home). Interim, cheap guard: when promoting, warn/verify the target user's email against the supplier's `ownerEmail`.
- **Effort:** M (delete) / L (implement)

#### ✅ F3 [LOW] Slug uniqueness is check-then-act; a losing race or duplicate-slug rename surfaces as 500

> **Fixed 2026-08-04** — `DataIntegrityViolationException` is mapped to 409 `ALREADY_EXISTS` in `SupplierAdminController` (controller-level, because the violation surfaces at transaction commit inside the use-case proxy, after any handler-level try/catch around a non-flushing `save`).
- **Where:** `supplier/internal/application/SupplierHandler.java:34-37` (`existsBySlug` then `save`); DB backstop `Supplier.java:50-51` (`unique = true`) / `db/create.sql` suppliers table
- **Problem:** Two concurrent registrations of names that slugify identically ("Café X" / "Cafe X") both pass the check; the loser dies with an unmapped `DataIntegrityViolationException` → 500 instead of the 409 the sequential path gets.
- **Fix:** Catch `DataIntegrityViolationException` around the save in `register` and rethrow `SupplierException.SlugAlreadyExists(slug)` (already mapped to 409).
- **Effort:** S

#### ✅ F4 [LOW] Logo uploads inside the transaction leak orphaned media on rollback

> **Fixed 2026-08-04** — `SupplierLogos.upload` registers a `TransactionSynchronization`: on rollback the just-uploaded media id is delete-requested from a fresh `REQUIRES_NEW` transaction (the module-listener flow only fires after a commit).
- **Where:** `supplier/internal/application/SupplierHandler.java:39-41` (register) and `:141-147` (setLogo): `logos.upload(...)` runs before/with the save inside `@Transactional`
- **Problem:** The media upload is a non-transactional side effect (`SupplierLogos.upload` → `UploadMediaUseCase`); if the surrounding transaction rolls back (slug race, constraint violation), the uploaded media row/file survives unreferenced — and the media sweepers are disabled by default (CC-9), so it never gets cleaned. The delete direction is safe (`requestDelete` publishes an event consumed after commit).
- **Fix:** Upload after the aggregate state is settled and publish a compensating `DeleteRequested` from a `@TransactionalEventListener(AFTER_ROLLBACK)` helper, or simply accept + document the leak and enable the staging sweeper for `entityType="supplier"`.
- **Effort:** S

#### ✅ F8 [LOW] `validate`/`invalidate` are not idempotent, unlike every other lifecycle mutation

> **Fixed 2026-08-04** — both early-return when the state already matches; re-validating keeps the original `validatedAt`/`validatedBy` audit trail (unit-tested).
- **Where:** `supplier/internal/domain/supplier/Supplier.java:118-136` vs the guarded `activate` (`:141-148`), `deactivate` (`:163-170`), `assignService` (`:199-205`)
- **Problem:** Re-validating an already-validated supplier overwrites `validatedAt`/`validatedBy` (losing the original audit trail) and re-emits `Validated`; `invalidate` on a never-validated supplier still emits `Invalidated`. Every other transition no-ops when already in the target state. (`suspend` re-emitting is documented — "re-suspending updates the note" — and fine.)
- **Fix:** Early-return in both when the state already matches, mirroring `activate`/`deactivate`.
- **Effort:** S

### Organization

#### ✅ F9 [LOW] `SupplierQueries.isActiveSupplier` returns a tri-state `Boolean` (TRUE/FALSE/null)

> **Fixed 2026-08-04** — the port now returns `Optional<Boolean>` (empty = unknown supplier); both callers updated (`iam` `.orElse(false)` fail-closed, `promocode` `.isEmpty()` existence probe).
- **Where:** `supplier/SupplierQueries.java:18-23`; callers `iam/internal/application/ChangeUserRoleHandler.java:59-63`, `promocode/internal/application/PromoCodeHandler.java:112`
- **Problem:** The null-means-unknown contract is documented and both current callers handle it, but a boxed `Boolean` in a condition auto-unboxes to an NPE for the next careless caller — an API shape that invites misuse where `Optional<Boolean>`, an enum (`ACTIVE/INACTIVE/UNKNOWN`), or two methods (`exists` + `isActive`) would not.
- **Fix:** Prefer an `Optional<Boolean>` (or small enum) on the port; mechanical change for the two call sites.
- **Effort:** S

### Performance

#### ✅ F7 [MED] Every list-shaped read is `findAll` + two per-row EAGER collection loads (1+2N queries)

> **Fixed** (commit d6eae92) — `@BatchSize(50)` on both collections, `findByIdIn` for `summariesByIds`, scalar `findStatusById` for the status probe, and `findByStatusAndValidatedTrue` narrows the selectable base set in the database.
- **Where:** `supplier/internal/domain/supplier/Supplier.java:73-81` (two `@ElementCollection(fetch = EAGER)` with default SELECT fetch mode); triggered from `supplier/internal/queries/SupplierQueriesHandler.java:94` (search), `:79` (selectable), `:71` (summariesByIds — which also scans all suppliers instead of `findAllById`, `:66-75`)
- **Problem:** EAGER on an `@ElementCollection` still issues one secondary select per collection per entity, so an admin list page of N suppliers costs 1+2N statements; `summariesByIds` — advertised as "the batch lookup … no N+1" (`SupplierQueries.java:38-42`) — actually loads *every* supplier with both collections to return a handful of summaries for catalog cards. Tolerable at dozens of suppliers, but this is the hot storefront-adjacent path (catalog gateway) and grows linearly.
- **Fix:** Add `@org.hibernate.annotations.Fetch(FetchMode.SUBSELECT)` to both collections (whole list → 3 statements), and use a derived `findAllByIdIn(Collection<UUID>)` on `SupplierReadRepository` for `summariesByIds`. The in-memory filter/sort/page approach itself is fine and documented (`SupplierReadRepository.java:12-15`).
- **Effort:** S

### Security

#### ✅ F5 [MED] Deactivation/suspension never curtails the supplier's users — the documented iam contract is unimplemented (CC-1, CC-5)

> **Fixed 2026-08-04** — enforcement is a live status check, not an event-driven flag: the shared `SupplierAccessGate` port (in `shared/web`, because supplier → security would close the security → iam → supplier cycle) is implemented by `SupplierAccessGateAdapter` over the scalar status lookup and consulted (a) on every `@CurrentSupplier` resolution in `CurrentPrincipalArgumentResolver` (403 for non-ACTIVE, covering tokens already in flight and sliding renewals) and (b) at sign-in in `AuthController` (403 `SUPPLIER_ACCESS_REVOKED`, no token minted). The stale `SupplierEvent` Javadoc promise was corrected.
- **Where:** `supplier/SupplierEvent.java:12-13` ("`Deactivated` is the signal iam *will later use* to destroy a deactivated supplier's sessions"); a repo-wide grep shows no iam/security listener for any `SupplierEvent` (only catalog, transfers, promocode consume the module)
- **Problem:** After `POST /{id}/deactivate`, catalog unpublishes and transfers stand down (good), but the supplier's user accounts keep `ROLE_SUPPLIER` + `supplierId`, existing JWTs stay valid (no revocation, CC-5), and re-login keeps minting supplier tokens (iam's authenticate path never consults supplier status). Path rules check only the role (CC-1), so a deactivated supplier retains indefinite access to everything under `/api/supplier/**` that doesn't independently gate on supplier status — e.g. reading all assigned bookings incl. customer names/pickup data (`booking/internal/web/supplier/SupplierBookingController.java:34-49` filters only by `supplierId`) and editing unpublished excursions/vehicles. Only *new* provider-gated actions hit `isActiveSupplierWithService`.
- **Fix:** Implement the promised consumer: an iam listener on `SupplierEvent.Deactivated`/`Suspended` that flags the linked users (deny at token issue + at `CurrentSupplier` resolution), or a central supplier-status check where `SupplierRole` is resolved. Cross-module — coordinate with iam/security; supplier-side, at minimum correct the `SupplierEvent` Javadoc so the gap is not documented as already-planned-and-handled.
- **Effort:** L

#### F6 [MED] Payout bank data (IBAN) is stored plaintext with no audit trail on changes
- **Where:** `supplier/internal/domain/supplier/PayoutDetails.java:18-24` (raw `iban` column); `db/create.sql:52` (`supplier_payout` — plaintext `iban varchar(255)`, and no PK/unique on `(supplier_id, currency)`)
- **Problem:** App-side exposure is well handled (masked everywhere, no PII in events), but the raw IBAN sits unencrypted in a table with no key, so any DB/backup access yields full bank details; `PayoutAssigned` events carry only the currency, so there is no record of *what* changed or by whom (the `Register`/`Validate` commands carry actors, `AssignPayout` does not). The one-account-per-currency invariant is app-only — concurrent `assignPayout` calls can insert duplicate currency rows the DB won't reject.
- **Fix:** Encrypt the IBAN column (JPA `AttributeConverter` over pgcrypto/AES with a key from the environment); add `changedBy` to `AssignPayout`/`RemovePayout` and the corresponding events; add a unique index on `supplier_payout(supplier_id, currency)` in `create.sql` (CC-4: hand-edit, don't re-run the export).
- **Effort:** M

## Minor items (uncurated)

- `Supplier.updateProfile` never re-derives the slug on rename, so a renamed company keeps a slug advertising the old name in catalog detail URLs (`Supplier.java:95` sets it once; gateway exposes it at `catalog/internal/external/SupplierGateway.java:53`) — likely intentional slug stability; worth one Javadoc sentence saying so.
- No supplier self-service exists at all: `/api/supplier/**` (catalog, transfers, transferref, booking) never exposes the supplier's own profile/payout/logo — partners cannot even *read* their company record; all bank details are dictated to admins out-of-band. Product gap to note alongside F2.
- `SupplierSearch` Javadoc says "size … default applied by the reader" — true, but the clamp values (20 default / 100 max) live only in `SupplierQueriesHandler.java:103`; consider constants on `SupplierSearch`.

## Cross-cutting items affecting this module

- **CC-1:** `/api/admin/suppliers` relies solely on the path rule (no method security); no ownership model applies (admin-only module), but the missing supplier-status enforcement on supplier-audience endpoints is the F5 finding.
- **CC-2:** Another duplicated module-local `ErrorResponse` record (`supplier/internal/web/SupplierAdminController.java:259`) — though this controller's handler set is above the repo baseline (validation + typed rule mapping).
- **CC-3:** `size` request param has no `@Max` (`SupplierAdminController.java:65`) but is clamped to 100 in `SupplierQueriesHandler.java:103` — mitigated locally.
- **CC-4:** `db/create.sql:52-53` — `supplier_payout` and `supplier_service` have no PK and no unique `(supplier_id, currency)` backstop (see F6); slug uniqueness exists only via the entity annotation under ddl-auto.
- **CC-5:** Supplier JWTs embed `supplierId` at login with 1h TTL and no revocation — the enabler of F5; the known `SecurityMapper.fromJwt` NPE on a missing `supplierId` claim is documented in `security/docs/token-web.md`.
- **CC-7:** 3 test classes, all substantive (aggregate unit, module round-trip, controller `@SpringBootTest`), but `SupplierQueriesHandler` (filters, paging clamp, tri-state) has no unit tests and F5/F1 behaviours are untested by nature.
- **CC-9:** The self-registration scaffolding (F2) is this module's dead-code entry; media sweepers being disabled turns F4's leak permanent.

## Notes for the root summary

- iam: implement or delete `UserRoleChangedListener` (TODO at `iam/internal/application/UserRoleChangedListener.java:16`) — it is the natural home for both supplier provisioning (F2) and deactivation revocation (F5, with security's `CurrentSupplier` resolution as the enforcement point).
- transfers: once `SupplierEvent.ProfileUpdated` exists (F1), `TransferLiveFactory`/recompute should listen for it to refresh `supplierName` snapshots.
- Product/API: no supplier self-service portal endpoint for the supplier's own profile/payouts exists anywhere — worth an explicit roadmap decision (it also determines whether `ownerEmail`/self-registration should be finished or removed).
