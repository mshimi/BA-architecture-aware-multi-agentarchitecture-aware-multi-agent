# promocode — Queries & Web Review
_Reviewed 2026-07-25 at commit 1c656a4 (working tree) · 8 files reviewed · docs-only review, no code changed_
_Scope: `promocode/internal/queries` (PromoCodeQueriesHandler, PromoCodeView, PartnerView, TravelAgencyView) and `promocode/internal/web` (PromoCodeAdminController, TravelAgencyAdminController, StreetPromoterAdminController, PromoCodeErrors)_

## Queries

### What's already good

- `withPartnerNames` resolves every attribution name for a page of codes in one batch — the class Javadoc promises "no N+1" and the code delivers it.
- All handler methods are `@Transactional(readOnly = true)`, views are flat records, and the in-memory-filtering trade-off is stated up front with its rationale (small reference sets, marketing-scale data) rather than left implicit.
- `listWorkers` deliberately throws `AgencyNotFound` for an unknown agency (admin typo guard) instead of returning a silently empty list — and documents why.

### Findings

#### Logic & correctness

##### Q1 [LOW] `workerCount` silently includes deactivated workers
- **Where:** `promocode/internal/queries/PromoCodeQueriesHandler.java:47-53` (`workerCounts` groups all `AGENCY_WORKER` partners, no active filter); same in `agencyDetail` (`:59-65`, `workers.size()`).
- **Problem:** An agency whose five workers were all deactivated still lists `workerCount = 5`. Neither the view (`TravelAgencyView.workerCount`) nor the handler Javadoc says whether the head-count means "ever" or "currently active", so the admin UI can't know what it is showing.
- **Fix:** Decide the semantics (active-only is the useful one for "who can still hand out lists"), filter accordingly, and document it on `TravelAgencyView`.
- **Effort:** S

#### Organization

##### Q2 [LOW] ~~Attribution stats are collected but never surfaced~~ — DONE
- **Resolved** by `PromoCodeReportQueriesHandler` + `GET /api/admin/promo-codes/report` (estate report:
  per-code standing/reversed counts, per-currency money, reach; `?partnerId=` narrows to one worker's
  codes) and `GET /{id}/report` (per-code detail). Per-PERIOD landed 2026-09-05: `?from=&till=`
  (inclusive UTC dates) window the use figures on `redeemed_at` — "what did partner X's codes do in
  August" is one request.

#### Readability

##### Q3 [LOW] Silent filter precedence in `codes()`
- **Where:** `promocode/internal/queries/PromoCodeQueriesHandler.java:93-99`.
- **Problem:** `batchId` beats `partnerId` beats "all" — a request combining `?partnerId=X&batchId=Y` silently ignores `partnerId` even when batch Y belongs to another partner. Nothing documents or rejects the combination.
- **Fix:** One Javadoc sentence on `CodeFilter` declaring the precedence, or apply the ignored filters as post-filters so combinations mean what they say.
- **Effort:** S

#### Performance

##### Q4 [MED] Every unfiltered code listing loads and sorts the whole table in memory
- **Where:** `promocode/internal/queries/PromoCodeQueriesHandler.java:91-119` (`findAllNewestFirst()` at `:98`, in-memory `subList` paging at `:115-118`).
- **Problem:** Unlike agencies/partners (genuinely small reference sets), promo codes grow structurally — one printable batch is up to 500 rows, and every worker can get sheets repeatedly. Each admin page view materializes and sorts every code ever minted to serve a 50-row page. The Javadoc's "thousands at most" assumption is a hope, not an invariant.
- **Fix:** Push `active`/`code-contains`/partner filters and pagination into the repository (derived query with `Pageable`, or jOOQ) once listing latency is felt; keep in-memory handling for the already-bounded `partnerId`/`batchId` paths (≤ batch size).
- **Effort:** M

##### Q5 [LOW] `partnerNames` loads every partner to resolve a handful of ids
- **Where:** `promocode/internal/queries/PromoCodeQueriesHandler.java:152-162` (`partners.findAll()` at `:156`, then in-memory filter).
- **Problem:** Resolving the ≤ page-size distinct partner ids of one listing fetches the entire `promo_partners` table. Defensible while partners number in the dozens, but it's the port's gap (`PartnerRepository` has no bulk-by-id finder), not a real design choice.
- **Fix:** Add `List<Partner> findAllById(Collection<UUID>)` to the port (Spring Data provides it for free) and use it here.
- **Effort:** S

## Web

### What's already good

- `PromoCodeAdminController.list` clamps page size with `Math.clamp(size, 1, 200)` (`PromoCodeAdminController.java:82`) — the module is a positive counterexample to the codebase-wide unbounded-pagination pattern (CC-3).
- One exhaustive `PromoCodeException → HTTP` switch in `PromoCodeErrors`, delegated to by all three controllers — the sealed hierarchy means a new exception type fails compilation here instead of falling through to a 500.
- Proper REST hygiene: 201 + Location on creates, 204 on state changes, 404 via empty-`Optional` mapping, request records with `@Valid`, package-private controllers, audience-correct `/api/admin/**` prefixes.
- Both MockMvc test classes assert the *error contract* (status + `$.code`) as well as happy paths, including admin-role gating.

### Findings

#### Logic & correctness

##### W1 [MED] Worker deactivation ignores the agency in the path
- **Where:** `promocode/internal/web/TravelAgencyAdminController.java:98-103`; `promocode/internal/application/PartnerHandler.java:47-53` (no agency/type check).
- **Problem:** `POST /api/admin/travel-agencies/{agencyId}/workers/{workerId}/deactivate` never verifies that `workerId` is a worker *of* `agencyId` — or a worker at all. Any partner id (another agency's worker, even a street promoter) is deactivated through any agency's URL. All admins are equally privileged (CC-1), so this is not an authz bypass, but a stale or copy-pasted id silently deactivates the wrong person, and the nested route's implicit contract ("this resource belongs to this parent") is false.
- **Fix:** In the handler (or a dedicated `deactivateWorker(agencyId, workerId, adminId)`), load the partner and require `type == AGENCY_WORKER && agencyId.equals(partner.agencyId())`, else `PartnerNotFound` → 404.
- **Effort:** S

##### W2 [LOW] Unknown batch id returns 200 with an empty sheet
- **Where:** `promocode/internal/web/PromoCodeAdminController.java:93-96`; `PromoCodeQueriesHandler.batch` (`:129-133`) returns an empty list for unknown ids.
- **Problem:** `GET /api/admin/promo-codes/batches/{batchId}` with a mistyped id yields `{"batchId": "...", "codes": []}` — indistinguishable from a real batch whose codes vanished; a print flow shows a blank sheet instead of an error. Contrast `GET /{id}`, which correctly 404s.
- **Fix:** 404 when the code list is empty (a batch cannot exist with zero codes — generation is all-or-nothing with `count >= 1`).
- **Effort:** S

#### Security

##### W3 [MED] No length caps on free-text fields — over-long input becomes a 500
- **Where:** `promocode/internal/web/TravelAgencyAdminController.java:110-114` (`AgencyRequest`, `WorkerRequest`), `StreetPromoterAdminController.java:66` (`PromoterRequest`), `PromoCodeAdminController.java:109-118` (`note` in both create records); schema: `name`/`note`/`phone`/`email`/`contact_person` are all `varchar(255)` (`src/main/resources/db/create.sql:47-49`).
- **Problem:** None of the string fields carries `@Size`, and `email` has no `@Email`. A 300-character name or note passes validation and dies at flush with `DataIntegrityViolationException` — an unmapped 500 instead of a 400 with a field message (`PromoCodeErrors` only handles `PromoCodeException`). Admin-only surface, so severity is capped, but every request record in the module has the gap.
- **Fix:** `@Size(max = 255)` on all free-text fields (a tighter 100 for names would be saner), `@Email` on `AgencyRequest.email`. A `MethodArgumentNotValidException` handler is the codebase-wide gap (CC-2) — not re-scoped here.
- **Effort:** S

### Minor items (uncurated)

- URL naming: batch creation is `POST /promo-codes/batch` (singular) but batch reads are `GET /promo-codes/batches/{id}` (plural) — `PromoCodeAdminController.java:61,93`; pick one.
- `@Max(500)` on `GenerateBatchRequest.count` (`PromoCodeAdminController.java:114`) duplicates `PromoCodeHandler.MAX_BATCH` as a literal — see application minor items.
- `CreatedResponse(UUID id)` is defined identically in `TravelAgencyAdminController` and `StreetPromoterAdminController` — harmless per-controller records, but a shared `web/views` record would match other modules.
- `TravelAgencyAdminController.detail` returns the queries-layer `PromoCodeQueriesHandler.AgencyDetail` type directly in the response signature — consistent with how this module treats its query views as the response shape, just worth knowing the queries record *is* the wire contract.
