# markup — Improvement Review
_Reviewed 2026-07-25 at commit 1c656a4 (working tree) · 18 files reviewed (16 module + 2 tests) · docs-only review, no code changed_
_Scope: `markup/**` (root API, internal/{application, domain, infrastructure, queries, web}) + `src/test/java/com/example/demo/markup/**`_

## Purpose

The platform's margin: admin-authored percentage markups, scoped by `(serviceType, serviceId, supplierId)` and resolved down a specificity ladder to turn a supplier NET price into the customer selling price. Written only by admins (`/api/admin/markups`); read by catalog, cart and transfers through the `MarkupProvider` SPI (each wraps it in its own anti-corruption `MarkupGateway`). Publishes a single `MarkupEvent.Changed` per write, which the resolver's own cache invalidates on. The percentage *application* (rounding HALF_UP to currency minor units) lives in the consumers (`cart/MarkedUpPrice`, catalog `StorefrontMarkup`), not here — this module only stores and resolves the number. Already-quoted carts are unaffected by markup changes by design: cart snapshots the percentage + rule id at add-to-cart time (`cart/internal/cart/application/AddCartItemUseCase.java:126,181`), so a markup edit only affects new quotes.

## Current-state map

```
markup/
├─ MarkupProvider.java       SPI port: batch resolve + DEFAULT_PERCENTAGE(50) + sentinel DEFAULT_MARKUP_ID
├─ ExcursionTitleSource.java inbound SPI: batch id → excursion title (catalog implements; see 2026-08-15)
├─ MarkupUseCase.java        write API (create w/ replaceExisting, deactivate) — root-interface style
├─ MarkupQueries.java        read API (listActive, history)
├─ MarkupScope.java          specificity ladder enum (EXACT 6 … GLOBAL 1, DEFAULT 0)
├─ MarkupEvent.java          sealed; single Changed(markupId) — tiny payload
├─ MarkupException.java      sealed exception hierarchy (7 leaf types)
├─ MarkupView.java           flat admin row view
└─ internal/
   ├─ application/MarkupHandler.java        @UseCase; validate → scope check → deactivate+insert → publish
   ├─ domain/Markup.java, MarkupRepository  immutable rows (active→inactive one-way); plain port
   ├─ infrastructure/MarkupJpaRepository, MarkupRepositoryAdapter (in-memory scope match),
   │                 MarkupResolver.java    MarkupProvider impl: volatile snapshot + 60s TTL + event eviction
   ├─ queries/MarkupQueriesHandler.java     entity→view mapping, in-memory sort (no jOOQ)
   └─ web/MarkupAdminController.java        /api/admin/markups; exhaustive sealed-exception switch advice
```

Tests: `MarkupResolverTest` (pure unit, ladder + default), `MarkupHandlerTest` (Mockito, conflict/replace/validation) — no Spring context in either.

## Top priorities

_Status 2026-08-04: all findings fixed (F1 on 2026-07-26; F2–F5 on 2026-08-04)._

1. ✅ **F1 (HIGH)** — enforce "at most one active row per scope" in the database; today it is check-then-act only and a concurrent create corrupts price resolution nondeterministically.
2. ✅ **F2 (MED)** — bound and scale-check the percentage on create; a fat-fingered `5000` or a `12.345` (silently rounded by the `numeric(38,2)` column) flows straight into every storefront price.
3. ✅ **F3 (LOW)** — tighten the `MarkupProvider` contract for null `serviceType` (probe-key collision mislabels the resolved scope).

## What's already good

- `MarkupResolver` is a textbook hot-path cache: volatile snapshot + double-checked locking, the `@ApplicationModuleListener` invalidation takes the same lock so a stale rebuild can never overwrite a fresh eviction, and the 60s TTL is correctly documented as the cross-instance staleness bound only (`internal/infrastructure/MarkupResolver.java:60-74`).
- The sealed `MarkupException` + exhaustive `switch` in `MarkupAdminController.onMarkupException` (`internal/web/MarkupAdminController.java:65-100`) means a new exception type is a compile error, not a forgotten 500 — the best error-contract implementation among the small modules.
- Immutable rows with deactivate+insert "edits" give a free, complete audit history, and `MarkupHandlerTest.createWithReplaceDeactivatesTheExistingAndInsertsTheNew` pins the invariant.
- Both test classes are genuine unit tests (no `@SpringBootTest`) — the counter-example to the codebase-wide CC-7 pattern. The module `package-info.java` is accurate against the code (rare — see CC-8 elsewhere).
- The `DEFAULT_MARKUP_ID` sentinel + `isDefault()` (`MarkupProvider.java:22-27`) is an honest way to report "no rule matched" without null-tunneling, and the Javadoc distinction between "no rule covers this" and "the caller passed garbage" (`MarkupProvider.java:30-33`) is exactly right.

## Findings

### Logic & correctness

#### F1 [HIGH] "At most one active row per scope" is check-then-act only — concurrent creates leave two active rows and nondeterministic price resolution ✅ Fixed 2026-07-26

> **What landed:** the partial unique index the finding specifies, as migration `V11` — over COALESCEd scope keys (a plain unique is useless because the scope columns are nullable and NULLs never collide) restricted to `WHERE active`. It **deactivates** rather than deletes pre-existing duplicates, keeping the newest per scope, since a markup is an audit-bearing record.
>
> The violation is mapped to the existing `ScopeConflict` / 409 in the controller advice, not caught in `MarkupHandler.create`: it surfaces when the transaction flushes, by which point Postgres has aborted it. Same shape as favorites F1.
- **Where:** `markup/internal/application/MarkupHandler.java:36-43` (find-then-insert, no lock), `markup/internal/infrastructure/MarkupRepositoryAdapter.java:37-43` (the "check" is an in-memory scan of all active rows), `markup/internal/infrastructure/MarkupResolver.java:76-82` (`buildIndex` — `HashMap.put`, last row in unspecified `findByActiveTrue()` order silently wins on key collision); `src/main/resources/db/create.sql:38` (the `markups` table has no unique constraint on the scope columns).
- **Problem:** Two admins (or one double-submit) creating at the same scope both pass `findActiveAtScope` and both insert; the module's core invariant — documented in `package-info.java:7-8`, `Markup.java:23-24` — is enforced nowhere in the database. Afterward the resolver indexes both rows under the same key and whichever loads last wins, so the selling price of every affected excursion flips nondeterministically between deploys/cache rebuilds. `replaceExisting` deactivates only the single row it found, so duplicates persist through "edits".
- **Fix:** add a partial unique index (nulls make a plain unique constraint useless): `create unique index uq_markups_active_scope on markups (coalesce(service_type,''), coalesce(service_id,'00000000-0000-0000-0000-000000000000'), coalesce(supplier_id,'00000000-0000-0000-0000-000000000000')) where active` — per CC-4 this must go into dev `schema.sql` (idempotent) and hand-edited into `db/create.sql`. In `MarkupHandler.create`, catch `DataIntegrityViolationException` and rethrow `MarkupException.ScopeConflict`. Optionally make `buildIndex` log a warning on key collision as a canary.
- **Effort:** M

#### ✅ F2 [MED] Percentage is unbounded above and silently rounded to 2 dp by the column — no cap, no scale check on a number that multiplies every price

> **Fixed 2026-08-04** — `MarkupHandler.validate` rejects `stripTrailingZeros().scale() > 2` and values above the `MAX_PERCENTAGE = 1000` cap, both as `InvalidPercentage` (which gained a message constructor) → 400. Zero stays legal. Unit-tested including the trailing-zeros case.
- **Where:** `markup/internal/application/MarkupHandler.java:71-78` (`validate` checks only null/negative), `src/main/resources/db/create.sql:38` (`percentage numeric(38,2)`), `markup/MarkupUseCase.java:26-33` (`CreateMarkup` — no constraint documented), `markup/internal/web/MarkupAdminController.java:102-108` (request record, no `@Valid`/bounds).
- **Problem:** `percentage = 5000` (typo for `50.00`) is accepted and immediately becomes a 50× selling price on the storefront (the resolver cache picks it up within 60s). Separately, a value like `12.345` is accepted by the handler but rounded to 2 dp by Postgres on insert, so what the admin saw acknowledged is not what resolves — silent money-math drift between the accepted command and the stored rule.
- **Fix:** in `validate`: reject `percentage.scale() > 2` (or normalize with `setScale(2, RoundingMode.UNNECESSARY)` and let `ArithmeticException` map to `InvalidPercentage`), and add an upper bound (e.g. `> 1000` → new `MarkupException.InvalidPercentage` message or a dedicated leaf). Zero stays legal (sell at cost).
- **Effort:** S

#### ✅ F3 [LOW] A null `serviceType` request collides probe keys and mislabels the resolved scope

> **Fixed 2026-08-04** — the type-carrying probes (EXACT, TYPE_SERVICE, TYPE_SUPPLIER, TYPE) are gated on `serviceType != null`, so a typeless request resolves only the SUPPLIER/GLOBAL rungs with truthful scope labels; decision documented on `MarkupRequest`. Unit-tested both rungs.
- **Where:** `markup/internal/infrastructure/MarkupResolver.java:91-98` (probe list), `markup/MarkupProvider.java:41-46` (`MarkupRequest` Javadoc constrains `serviceId`/`supplierId` but is silent on `serviceType`).
- **Problem:** With `serviceType == null`, the TYPE_SUPPLIER probe key `key("", "", supplier)` is identical to the SUPPLIER key and the TYPE key equals the GLOBAL key — a SUPPLIER-scope row is then reported as `MarkupScope.TYPE_SUPPLIER` (and GLOBAL as TYPE) in `MarkupResult`. The percentage is still correct, and all three current gateways always pass a concrete type, so this is latent — but the SPI is public and the mislabeled scope would poison any audit/debug consumer of `MarkupResult.scope()`.
- **Fix:** either reject null `serviceType` like `supplierId` (new `MissingServiceType` leaf) or gate the TYPE_SERVICE/TYPE_SUPPLIER/TYPE probes on `req.serviceType() != null` the way EXACT/TYPE_SERVICE are gated on `hasService`. Document the decision on `MarkupRequest`.
- **Effort:** S

#### ✅ F4 [LOW] `deactivate` with a null id throws `NotFound(null)` — a validation error surfaces as 404 "not found: null"

> **Fixed 2026-08-04** — new `MissingMarkupId` leaf (mirroring `MissingAdminId`), mapped to 400 `MISSING_MARKUP_ID` in the exhaustive controller switch.
- **Where:** `markup/internal/application/MarkupHandler.java:58-61`; mapped at `markup/internal/web/MarkupAdminController.java:70-73`.
- **Problem:** A null `markupId` is a caller bug (the web layer can't even produce it — `@PathVariable UUID` — so this only triggers for programmatic callers), yet it is classified as `NotFound` → HTTP 404 with the message "markup: not found: null" instead of a 400-class validation failure, inconsistent with how `MissingAdminId` is handled two lines up.
- **Fix:** throw a validation-flavored exception (reuse `MissingAdminId`'s pattern, e.g. a `MissingMarkupId` leaf mapped to 400), or `Objects.requireNonNull` since only in-process callers can hit it.
- **Effort:** S

### Organization

#### ✅ F5 [LOW] `MarkupView` omits `deactivatedByAdminId` — the audit trail records who deactivated, but no read surface can show it

> **Fixed 2026-08-04** — `deactivatedByAdminId` added to `MarkupView` and `Markup.toView` (additive JSON field; frontend unaffected until it chooses to render it).
- **Where:** `markup/MarkupView.java:13-24` (no such component), `markup/internal/domain/Markup.java:66-67` (field exists and is written), `markup/internal/domain/Markup.java:123-126` (`toView` drops it).
- **Problem:** The deactivate command deliberately captures the acting admin (`DeactivateMarkup.adminId`, enforced by `MissingAdminId`), but the history view — the module's stated audit surface (`MarkupQueries.java:15`) — can never display it. Half the audit feature is write-only.
- **Fix:** add `UUID deactivatedByAdminId` to `MarkupView` and `toView`.
- **Effort:** S

## 2026-08-04 — feature sweep (post-review additions)

What landed beyond the findings, in one pass with the admin SPA:

- **Validity windows (seasonal markups):** `valid_from`/`valid_until` on the row (half-open, null =
  unbounded); the resolver only applies rows whose window contains now, falling through the ladder
  otherwise, so seasonal margins can be pre-staged. V6 replaces the V2 partial unique index with a
  partial `EXCLUDE USING gist` constraint (btree_gist) — "no overlapping window per active scope".
  `replaceExisting` now supersedes <em>every</em> overlapping row.
- **Paged, filterable list (closes CC-3):** `MarkupQueries.search(MarkupSearch)` — history switch,
  serviceType/supplier filters, page/size (in-memory over the small set; paging bounds the response).
- **Server-side display names:** `MarkupView` carries `supplierName` (via `SupplierQueries.summariesByIds`)
  and `createdByAdminName`/`deactivatedByAdminName` (via iam `UserDirectory`). Excursion titles stay
  client-resolved — catalog's public ports only answer for live excursions.
  > **Superseded 2026-08-15** — `serviceName` now arrives enriched too, via markup's own inbound
  > `ExcursionTitleSource` SPI (catalog implements it in `catalog/internal/queries`). The SPI is declared
  > here, not consumed from catalog, because catalog already depends on markup for pricing and the reverse
  > import closes a module cycle — which is also why the original live-only limitation existed. See below.
- **Resolve preview:** `GET /api/admin/markups/resolve` returns the winning rule (or the default) for a
  concrete request — the ladder no longer has to be simulated mentally.
- **Configurable default:** `app.markup.default-percentage` (`MarkupProperties`), surfaced at
  `GET /api/admin/markups/config`; the SPI constant remains the default default.
- **Richer 409:** `ScopeConflict` carries the blocking row's id/percentage/createdAt so the dialog can
  show what "Replace existing" would supersede.
- **Write logging:** one INFO per create/deactivate in `MarkupHandler` (revenue-affecting admin writes).

## 2026-08-15 — excursion titles resolve server-side (admin N+1 removed)

Found while auditing the admin portal for N+1 fetching. The markups screen was the only real case in the
portal: `MarkupsTable.tsx` fired **one full `GET /api/admin/excursions/{id}` per distinct excursion-scoped
row** — measured at 18.6 KB and several statements per call — and read nothing from the response but `title`.

- **`markup/ExcursionTitleSource.java` (new):** inbound SPI, `titlesByIds(Collection<UUID>)` → id / slug /
  `Translated<String>` title. Batch by contract, and explicitly **not** live-filtered: a rule may be staged
  against a not-yet-published excursion and must still be nameable.
- **Declared here, implemented by catalog** (`catalog/internal/queries/ExcursionTitleSourceHandler`, backed by
  `ExcursionViewJooqRepository.findTitlesByIds` — one `id in (…)` over three columns, no whole-row read).
  The inversion is required, not stylistic: catalog already depends on this module through `MarkupProvider`,
  so importing catalog from here would close a cycle and fail `ModularityTests`. Same shape as catalog's own
  `ExcursionRatingSource` / `SoldSeatsProvider`, which review and excursionseats implement.
- **`MarkupView.serviceName`:** filled in `MarkupQueriesHandler.enrich` beside `supplierName`, over the page
  slice only. Additive field, so the controller's `version = "1"` contract is unaffected.
- The frontend fan-out is deleted; the table renders `m.serviceName` through `displayTranslated`, identical
  output to before. An id that no longer resolves still falls back to its 8-char prefix.

Result: a page of N excursion-scoped markups costs **one** extra query instead of N excursion reads.

## Minor items (uncurated)

- `MarkupScope.EXACT` display label is "Excursion (type + service + supplier)" (`MarkupScope.java:14`) — wrong noun for TRANSFERS/SAFARI_TRIPS rows; use "Service".
- ~~`DEFAULT_PERCENTAGE = 50` is a business-critical margin hard-coded in the SPI interface~~ — configurable since 2026-08-04 (see above).
- ~~No logging anywhere in the module~~ — create/deactivate log INFO since 2026-08-04.
- `MarkupQueriesHandler` sorts/filters in memory (fine for the small set, consistent with the adapter's documented in-memory scope match) — just don't grow a jOOQ projection here without also revisiting the adapter.

## Cross-cutting items affecting this module

- **CC-1:** `/api/admin/markups` (`internal/web/MarkupAdminController.java:31`) is gated only by the path rule (`AdminApiRules`, ROLE_ADMIN) — every admin can author/deactivate platform margins; the minted-but-never-checked `PERM_*` authorities would be the natural finer gate for a money-sensitive surface. No ownership dimension exists here, so nothing is *missing* beyond the global permission seam.
- **CC-2:** `MarkupAdminController.ErrorResponse` (`internal/web/MarkupAdminController.java:112`) is another module-local duplicate of the shared-nowhere error record; non-`MarkupException` failures (malformed JSON, type-mismatch) fall through to Boot's default body, bypassing the module's otherwise-exemplary contract.
- **CC-3:** `GET /api/admin/markups` has no pagination at all — worse than the register's `size`-without-`@Max` shape: `?history=true` (`internal/web/MarkupAdminController.java:43-46` → `MarkupQueriesHandler.java:33-38`) returns every row ever authored, and the immutable deactivate+insert design guarantees monotonic growth.
- **CC-4:** the invariant fix in F1 requires a partial unique index that JPA cannot express — it must live in dev-only `schema.sql` plus a hand edit to `db/create.sql` (`create.sql:38`); the same line shows `percentage numeric(38,2)` silently deciding the module's precision policy (F2).
- **CC-7:** atypically good here — 2 real unit-test classes, zero `@SpringBootTest`; the gap is the web layer (the exception→status switch and the `@CurrentAdmin` wiring have no test).

## Notes for the root summary

- The three consumer-side `MarkupGateway` classes (catalog, cart, transfers) are near-copies with the same batch/order-preserving mapping logic — expected under the ACL convention, but worth one shared example if a fourth consumer appears.
- Catalog's documented-but-missing markup resweep (no listener on `MarkupEvent.Changed`) is already recorded as catalog finding A8 (`catalog/docs/application-commercial.md`); markup's event contract is fine as is.
