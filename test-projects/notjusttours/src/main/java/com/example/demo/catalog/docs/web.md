# catalog — Web Review: admin, storefront, supplier controllers
_Reviewed 2026-07-25 at commit 1c656a4 (working tree) · 108 files reviewed (~55 deep-read; `web/inputs` records skimmed) · docs-only review, no code changed_
_Scope: `catalog/internal/web` (root advices + shared helpers), `web/admin` (19), `web/storefront` (12), `web/supplier` (11), `web/filters` (1), `web/views` (18), `web/inputs` (38)_

## What's already good

- **Supplier scoping is airtight and uniform.** Every one of the 11 supplier controllers passes `supplier.supplierId()` from `@CurrentSupplier` into the use-case command, and the shared guard `ExcursionUseCase.getOwnedBy` (`catalog/internal/application/usecases/excursion/ExcursionUseCase.java:46`) rejects a foreign excursion with `ExcursionNotFound` — a 404, so existence is never disclosed. Reads do the same in the controller (`web/supplier/ExcursionSupplierController.java:89` filters the row by ownership before mapping). I found **no** supplier endpoint that skips the check.
- **The public storefront API is deliberately hardened**: the calendar endpoint is addressed by slug, exposes none of the admin pricing knobs, caps the range at 3 months, and defaults sensibly (`web/storefront/LiveExcursionStorefrontController.java:144-171`); the listing page size is a fixed constant (`LISTING_SIZE = 20`), not caller-controlled; `StorefrontExcursionView` `@JsonIgnore`s the internal cost currency and carries a light supplier block with no audit (`web/storefront/StorefrontExcursionView.java:46`).
- **Money handling in the web layer is careful**: `StorefrontMarkup.apply` rounds the markup part `HALF_UP` to the currency's minor units to match the cart's `MarkedUpPrice` (`web/storefront/StorefrontMarkup.java:26-29`), and every call site applies `markUp(...)` *before* `convertTo(...)` as the Javadoc mandates.
- **The inputs package is a model of first-pass validation**: cross-field `@AssertTrue` rules with precise messages (`inputs/RegisterExcursionRequest.java:171-241`, `inputs/LaunchOfferRequest.java:115-153`, `inputs/OpenScheduleRequest.java:124-148`), per-element `@Pattern` on start-time lists, and `RegisterExcursionValidationAdvice` + `ValidationErrorResponse` return *all* violations grouped by field in one response — the only module with a `MethodArgumentNotValidException` handler at all.
- **List mappers batch cross-module resolution** — one `summariesByIds` supplier call, one city fetch, one markup batch per page (`web/views/ExcursionViewMapper.java:234-241`, `web/storefront/StorefrontExcursionMapper.java:187-203`) — no per-row SQL N+1.

## Findings

### Logic & correctness

#### W1 [MED] `CommercialAdminController` makes the documented "omitted = all" listings unreachable
- **Where:** `catalog/internal/web/admin/CommercialAdminController.java:64` (repeated at 81, 98, 115)
- **Problem:** All four read endpoints coerce a missing `active` param to `true`: `Boolean live = active != null ? active : true;`. `CommercialsQueries.schedules/prices/offers/stopSales` explicitly treat `null` as "return every row, paged" (`queries/CommercialsQueries.java:38-74`), and the controller's own Javadoc promises "omitted (all) are paged by `page`/`size`" — but with the coercion an admin can never list *all* schedules/prices/offers/stop-sales; omitting `active` silently returns only the live ones (unpaged, since `active=true` ignores `size`). Code, controller Javadoc and queries Javadoc disagree.
- **Fix:** Pass `active` straight through (`queries.schedules(excursionId, active, ...)`) and delete the coercion, or — if live-by-default is intended — fix the four Javadocs and give clients an explicit `active=null`-equivalent (e.g. `scope=all`). One line per endpoint.
- **Effort:** S

#### W2 [MED] Bad `dur`/`sort` values and negative `page`/`size` return 500, including on the public storefront listing ✅ Fixed 2026-07-26
- **Where:** `catalog/internal/web/LiveExcursionRequestParams.java:88` and `:106`; reached from `web/storefront/LiveExcursionStorefrontController.java:102-105` (public, unauthenticated) and `web/admin/LiveExcursionsAdminController.java:75-78`
- **Problem:** `durationRange` and `sort` throw `IllegalArgumentException` for an unknown token, and `PageRequest.of` throws it for a negative `page`/`size` (`web/admin/ExcursionAdminController.java:63`, `web/storefront/LiveExcursionStorefrontController.java:105`). None of the catalog's four advices handles `IllegalArgumentException`, so `GET /api/public/live-excursions?dur=xyz` (or `?sort=bogus`, `?page=-1`) is a 500 Internal Server Error — trivially triggerable by anyone, and logged as a server fault. Other modules do map this (e.g. `excursionref/internal/web/CategoryAdminController.java:121` has an `IllegalArgumentException` handler), so catalog deviates.
- **Fix:** Add an `@ExceptionHandler(IllegalArgumentException.class) → 400` to one of the module advices (or throw `ResponseStatusException(BAD_REQUEST, …)` from `LiveExcursionRequestParams`), and clamp `page` to `>= 0` / `size` to a bounded positive range where `PageRequest.of` is built.
- **Effort:** S
- **Fixed as:** `IllegalArgumentException` → `400 INVALID_INPUT` in the new app-wide `shared/web/ApiErrorAdvice`, so this is closed for every module at once rather than per advice. The `page`/`size` clamp itself is *not* done — a negative page is now a clean 400 instead of a 500, but CC-3's bounded-size policy is still open. Pinned by `ApiErrorContractTest` (which hits the public listing unauthenticated, as the finding describes).


#### W3 [LOW] SSR visit-tracking advice and the `/api/track` beacon can double-count the same excursion view
- **Where:** `catalog/internal/web/storefront/StorefrontVisitTrackingAdvice.java:61-77` and `web/storefront/StorefrontTrackingController.java:44-51`
- **Problem:** Both publish `AnalyticsEvent.ExcursionViewed` for a detail view — the advice fires on every 200 from the `details` endpoint (which the SSR server calls to render the page), the beacon fires when the hydrated client reports the view. Nothing correlates or dedupes the two, so a normally-rendered page can count twice. Additionally, `supports()` matches the handler by the method-name string `"details"` (`StorefrontVisitTrackingAdvice.java:54`) — renaming the controller method silently disables SSR tracking with no test or compile error.
- **Fix:** Pick one source per render path (e.g. advice only when no client beacon is expected, or have the beacon carry a "SSR already counted" flag), and replace the name match with a dedicated annotation (e.g. `@TrackExcursionView` on the handler) checked via `returnType.hasMethodAnnotation(...)`.
- **Effort:** M

#### W4 [LOW] `recompute` answers 409 for a nonexistent excursion
- **Where:** `catalog/internal/web/admin/LiveExcursionsAdminController.java:112-113`
- **Problem:** `live.isEmpty() || !PUBLISHED → 409 Conflict` conflates "no such excursion" with "exists but not live/published"; an unknown `excursionId` should be a 404. There is also a small TOCTOU window between the pre-check read and `recalculate.execute` (admin-only, low impact).
- **Fix:** Return 404 when the excursion id itself is unknown (a cheap `queries.byId`/exists check), keep 409 for the not-published-or-live case.
- **Effort:** S

### Organization

#### W5 [MED] ~200 lines of gateway-resolution logic duplicated between `StorefrontExcursionMapper` and `ExcursionViewMapper`
- **Where:** `catalog/internal/web/storefront/StorefrontExcursionMapper.java:185-356` vs `catalog/internal/web/views/ExcursionViewMapper.java:232-424`
- **Problem:** `batchSuppliers`, `batchCities`, `cityFrom`, `city`, `toCity`, `areaTransfers`, `area`, `categories`, `tags`, `infoItems`, `reviewPoints`, `bookingFields`, `englishOnly` and the `summaryBase`/`detailBase` field lists are near-verbatim copies differing only in the produced view type. Keeping the *view types* separate (public vs admin shape) is a sound, documented decision — but the *resolution* layer is pure duplication: a fix to unresolved-ref handling or a batching improvement must now be made twice and will drift (the tag `englishOnly` wrapping already exists in both).
- **Fix:** Extract a package-private `web`-level resolver (e.g. `ExcursionRefResolution` returning neutral resolved records: resolved supplier summary, city, named refs, booking-field merge) and have each mapper only translate those into its own view records. Keeps the storefront/admin decoupling while collapsing the copy.
- **Effort:** M

#### W6 [MED] Content controllers re-implement the shared error plumbing (2 local `noContent` + 2 identical `@ExceptionHandler` + 7 `ErrorResponse` copies module-wide) ✅ Fixed 2026-07-26
- **Where:** `catalog/internal/web/admin/ExcursionContentAdminController.java:99-122` and `web/supplier/ExcursionContentSupplierController.java:114-137`
- **Problem:** Both declare a private `noContent(Result…)` identical to `ExcursionEdits.noContent` and an `@ExceptionHandler(ExcursionException.class)` byte-for-byte identical to `ExcursionExceptionAdvice.onExcursionError` (`web/ExcursionExceptionAdvice.java:30-38`), plus their own `ErrorResponse` record. Together with the three advices and the two register controllers, the module carries **seven** structurally identical `ErrorResponse(String code, String message)` records (`ExcursionExceptionAdvice.java:41`, `CommercialsExceptionAdvice.java:32`, `QuotingExceptionAdvice.java:45`, `RegisterExcursionAdminController.java:72`, `RegisterExcursionSupplierController.java:71`, `ExcursionContentAdminController.java:121`, `ExcursionContentSupplierController.java:136`). The local handlers also shadow the advice's more specific `NotReadyForPublication` handler for anything thrown from those controllers (harmless today only because content edits never throw it).
- **Fix:** Delete the two local handlers + `noContent` + `ErrorResponse` records and rely on `ExcursionEdits.noContent` + the module advice (the register controllers' handlers differ deliberately — slug-conflict mapping without a 404 arm — and may stay, but should share one module-level `ErrorResponse`).
- **Effort:** S
- **Fixed as:** all seven `ErrorResponse` records are gone (the advices and controllers return the shared `ApiProblem` body), the content controllers' private `noContent` + duplicated handler are deleted in favour of `ExcursionEdits.noContent`/`orThrow`, and `RegisterExcursionValidationAdvice` + `ValidationErrorResponse` are deleted outright — `shared/web` returns the same `{code, fieldErrors}` plus a joined `message`. The register controllers' handlers stay (no 404 arm on a registration) and now document why.


#### W7 [LOW] `RegisterExcursionRequest` re-implements the `ExcursionEdits` input→domain conversions
- **Where:** `catalog/internal/web/inputs/RegisterExcursionRequest.java:288-355` vs `catalog/internal/web/ExcursionEdits.java:50-101`
- **Problem:** `toTransferAreas`, `toPaxRange`, `toDuration`, `toChildAdmission`, `toCancellationPolicy`, `toChildrenPolicies`, `toBookingFields` duplicate the same conversions (`ExcursionEdits`' own Javadoc even says "the same shapes `RegisterExcursionRequest` builds"). The min-pax default (`null → 1`), tier `sortOrder = 0` convention etc. now live in two places.
- **Fix:** Have `RegisterExcursionRequest.toCommand` call the static `ExcursionEdits` helpers (they are `public` and dependency-free), preserving the `null`-when-absent semantics where register differs from edit (`null` vs `List.of()`).
- **Effort:** S

#### W8 [LOW] `web/filters/MatchMode` is dead code
- **Where:** `catalog/internal/web/filters/MatchMode.java:8`
- **Problem:** The enum (and its whole `filters` package) is referenced by no other file in the tree — the "commercials read filters" its Javadoc mentions never materialised in this form.
- **Fix:** Delete the package, or move the enum next to the code that will actually use it when the filter lands.
- **Effort:** S

### Readability

#### W9 [LOW] All three audience `package-info`s claim the packages are "Empty for now" — 42 controllers later
- **Where:** `catalog/internal/web/admin/package-info.java:5`, `web/storefront/package-info.java:5`, `web/supplier/package-info.java:5`
- **Problem:** Each says "Empty for now: controllers are being reorganised per platform and will be (re)introduced here step by step", while the packages hold 19 / 12 / 11 files including the module's busiest controllers. Actively misleading for a newcomer scanning package docs.
- **Fix:** Rewrite each to a one-paragraph inventory (URL prefix, auth audience, notable controllers/advices), mirroring the good per-class Javadoc that already exists.
- **Effort:** S

#### W10 [LOW] "Fields only for now — the mapping is added later" is stale on all five commercials views ✅ Fixed 2026-08-04
- **Where:** `catalog/internal/web/views/ScheduleView.java:22`, `views/PriceView.java:20`, `views/OfferView.java:21`, `views/StopSaleView.java:17`, `views/ExcursionConfigView.java:17`
- **Problem:** Each view's Javadoc still ends with "**Fields only for now** — the `ExcursionViewMapper`-style mapping is added later", but `ScheduleViewMapper` / `PriceViewMapper` / `OfferViewMapper` / `StopSaleViewMapper` / `ConfigViewMapper` all exist and are wired into `CommercialAdminController`.
- **Fix:** Delete the five stale sentences.
- **Effort:** S

#### W11 [LOW] `ExcursionViewMapper.liveCards` and `ExcursionView` still describe a storefront role the storefront no longer uses
- **Where:** `catalog/internal/web/views/ExcursionViewMapper.java:131` ("A page of live storefront cards … public-safe"), `views/ExcursionView.java:22-31` ("admin vs supplier vs storefront" shapes), `views/package-info.java:8`
- **Problem:** Since the storefront got its own `StorefrontExcursionView`/`StorefrontExcursionMapper`, `liveCards` here only feeds the **admin** live listing (`liveSummariesForAdmin`), and `ExcursionView` no longer serves the public portal. The "public-safe" claim on an admin path invites someone to expose it publicly. `views/package-info.java` also names `SupplierQueries`/`ExcursionRefQueries` directly although the mapper goes through the `internal/external` gateways.
- **Fix:** Reword the three Javadocs to "admin live cards", "admin vs supplier", and "via the catalog gateways (`SupplierGateway`, `ExcursionRefGateway`, `GeographyGateway`)".
- **Effort:** S

#### W12 [LOW] `RegisterExcursionRequest.toCommand` Javadoc contradicts the mapping it documents
- **Where:** `catalog/internal/web/inputs/RegisterExcursionRequest.java:250-251` vs `:279-283`
- **Problem:** The Javadoc says "Media, the limited flag and guide languages are not part of this request yet, so they map to `null`" — but the method passes `galleryImages`/`videos`/`coverImage` (populated from multipart parts) and `guideLanguages` through; only `limited` is hard-coded `false`.
- **Fix:** Update the sentence to "media comes from the multipart parts, guide languages from the body; `limited` is not part of the request and maps to `false`".
- **Effort:** S

#### W13 [LOW] `RegisterExcursionValidationAdvice` name undersells its scope
- **Where:** `catalog/internal/web/RegisterExcursionValidationAdvice.java:22-23`
- **Problem:** The advice is scoped to the whole `catalog.internal.web` package and handles bean-validation failures for *every* catalog endpoint (schedules, offers, quoting, content edits …), but its name suggests it only covers registration — a maintainer adding validation handling for another endpoint may not find it.
- **Fix:** Rename to `CatalogValidationAdvice` (class-only rename, no API change).
- **Effort:** S

### Performance

#### W14 [LOW] Reference-table maps rebuilt per row in the live-card list paths
- **Where:** `catalog/internal/web/storefront/StorefrontExcursionMapper.java:75` and `web/views/ExcursionViewMapper.java:151` (each calling `categories(...)` at `StorefrontExcursionMapper.java:274-287` / `ExcursionViewMapper.java:334-347`)
- **Problem:** `categories(ids)` re-streams the *entire* category reference list into a fresh `Map` for every row on the page (20× per listing request). The underlying read is Caffeine-cached (`excursionref/internal/queries/ExcursionRefDetailCache.java:42`), so there is no extra SQL — but it is O(page × refTable) map building plus gateway re-mapping per request on the hottest public endpoint, while suppliers/cities/markups on the same path are correctly hoisted to one batch per page.
- **Fix:** Build the `Map<UUID, CategoryInfo>` once per `liveCards` call (like `batchSuppliers`) and pass it into the per-row lambda.
- **Effort:** S

#### W15 [LOW] Admin rate calendar has no range cap
- **Where:** `catalog/internal/web/admin/QuotingAdminController.java:50-61`
- **Problem:** `GET …/commercials/rates?from=…&to=…` accepts any span — the public counterpart caps at 3 months precisely because calendar computation walks every departure of every schedule in range (`web/storefront/LiveExcursionStorefrontController.java:158-161`), but an admin (or a leaked admin token) can request decades and pin a worker on a single call.
- **Fix:** Cap at a generous admin bound (e.g. 24 months) with a 400 beyond it, mirroring the storefront check.
- **Effort:** S

### Security

#### W16 [LOW] Track beacon accepts arbitrary, unverified excursion ids
- **Where:** `catalog/internal/web/storefront/StorefrontTrackingController.java:42-51` (`ExcursionViewRequest.excursionId` at `:70`)
- **Problem:** Any visitor with a guest token can POST `excursion-view` for any UUID at any rate: the id's existence is never checked and there is no throttle, so analytics view counts (which feed "social proof" displays) are trivially inflatable/pollutable. Impact is confined to analytics data quality — no authz or money path — hence LOW.
- **Fix:** Cheap existence check against the live projection (cached) before publishing, and/or rate-limit per visitor id; alternatively let the analytics module drop events for unknown excursions on consumption.
- **Effort:** S

## Change log — per-excursion display order (2026-08-17)

`ExcursionClassificationAdminController` gained `PUT` / `DELETE
/api/admin/excursions/{id}/classification/{categories|info-items|review-points}/order` (body `IdListRequest(ids)`
— the assigned ids in display order, a permutation; `DELETE` = back to the global order, idempotent) → 204 | 404 |
409 `CONCURRENT_EDIT` | 422 `InvalidReorder`, dispatched through `ReorderExcursionRefsUseCase` /
`ResetExcursionRefOrderUseCase` (`OrderableRef` enum, the `UnassignExcursionRefUseCase` shape). `ExcursionView`
(detail) gained `customOrder{categories, infoItems, reviewPoints}` so the console can offer "reset"; its
`categories` / `infoItems` / `reviewPoints` and the storefront's are now in EFFECTIVE order (see
`RefOrdering`) — before this they were in hash order. Behaviour change for the storefront: the info block is
grouped by kind (inclusions, exclusions, what to bring, notices) by default, shared refs before custom lines.

## Minor items (uncurated)

- `QuoteBookingRequest.PartyInput.childAges` elements are unvalidated — `null` entries or negative/absurd ages reach the domain (`inputs/QuoteBookingRequest.java:30-33`); an `@NotNull @Min(0) @Max(17)`-style element constraint would fail fast.
- The four commercials create endpoints return 201 without a `Location` header, and return the new id as a `String` (`offerId.toString()`) while every view serializes `UUID`s natively — `web/admin/OfferAdminController.java:39`, `PriceRuleAdminController.java:40`, `ScheduleAdminController.java:39`, `StopSaleAdminController.java:39`.
- `Boolean live` in `CommercialAdminController` would be a plain pass-through after W1; the boxed local + name (`live` vs param `active`) adds noise (`web/admin/CommercialAdminController.java:64`).
- `web/admin/ExcursionAttributesAdminController.java:77` and `web/supplier/ExcursionAttributesSupplierController.java:83` omit `@Valid` on `SetCityRequest` — harmless today (the record has no constraints; `null` deliberately clears), but inconsistent with every sibling endpoint.
- `OfferViewMapper.deriveState` uses `LocalDate.now()` (system zone) — fine while the whole domain does the same, but worth a shared clock if that ever changes (`web/views/OfferViewMapper.java:61`).

## Cross-cutting items affecting this module

- **CC-1 (authorization):** Catalog's web layer is the *good* citizen: path rules gate `/api/admin/**`→ADMIN and `/api/supplier/**`→SUPPLIER, and ownership is enforced per-request via `ExcursionUseCase.getOwnedBy` (`catalog/internal/application/usecases/excursion/ExcursionUseCase.java:46`) with every supplier controller passing `supplier.supplierId()` (e.g. `web/supplier/ExcursionAttributesSupplierController.java:78`, `web/supplier/ExcursionMediaSupplierController.java:62`). No missing ownership check found; `PERM_*` authorities remain unused here as everywhere.
- **CC-2 (error contract):** 4 of the app's 7 module advices live in this one package (`web/ExcursionExceptionAdvice.java:18`, `web/CommercialsExceptionAdvice.java:15`, `web/QuotingExceptionAdvice.java:18`, `web/RegisterExcursionValidationAdvice.java:22`) plus 4 controller-local handlers, with 7 duplicated `ErrorResponse` records (see W6). Catalog is also the only module with a `MethodArgumentNotValidException` handler — but enum/UUID binding failures on params/path (e.g. `?status=BOGUS`, `/guide-languages/XX`) still fall through to Spring Boot's default whitebox error body, and unknown `dur`/`sort` values 500 outright (W2).
- **CC-3 (unbounded pagination):** `size` has no `@Max` on `web/admin/ExcursionAdminController.java:53`, `web/admin/LiveExcursionsAdminController.java:74`, `web/supplier/ExcursionSupplierController.java:61`, and `web/admin/CommercialAdminController.java:62/79/96/113`. Negative values additionally 500 (W2). The storefront listing is immune (fixed `LISTING_SIZE`, `web/storefront/LiveExcursionStorefrontController.java:57`), and `DestinationsStorefrontController.java:36` clamps its `limit` — the pattern to copy.
- **CC-7 (test shape):** The catalog web layer *is* tested — `ExcursionAdminControllerTest`, `ExcursionSupplierControllerTest`, `ExcursionContentAdmin/SupplierControllerTest`, `LiveExcursionsAdminControllerTest`, `StorefrontTrackingControllerTest`, plus mapper/view tests under `src/test/java/com/example/demo/catalog/internal/web/` — but all as full-context `@SpringBootTest` + `@AutoConfigureMockMvc` (`ExcursionSupplierControllerTest.java:41-42`); zero `@WebMvcTest` slices. The commercials admin controllers (schedules/prices/offers/stop-sales/config/quoting) have no controller-level tests, which is how W1 survived.
- **CC-8 (stale docs):** the three "Empty for now" audience package-infos (W9), the five "Fields only for now" view Javadocs (W10), the storefront claims in `ExcursionViewMapper`/`ExcursionView`/`views/package-info` (W11) and the `toCommand` drift (W12).
- **CC-9 (dead/placeholder):** the public live views expose the placeholder social-proof figures — `fakeBookingCount`/`fakeReviewCount`/`fakeAverageRating` mapped straight into both live blocks (`web/views/ExcursionViewMapper.java:161-173`, `web/storefront/StorefrontExcursionMapper.java:170-183`); plus the dead `web/filters/MatchMode.java:8` (W8).

## Notes for the root summary

- `queries/ExcursionQueries.java:37` Javadoc claims "the search's free-text `name` is not applied", but `ExcursionViewJooqRepository.nameCondition` (`queries/ExcursionViewJooqRepository.java:165-179`) does apply it — queries-layer doc drift, noted here since the admin/supplier list endpoints depend on that filter (queries reviewer's scope).
- The catalog pattern of a per-module `IllegalArgumentException`-free advice vs the per-controller `@ExceptionHandler(IllegalArgumentException.class)` copies in excursionref/geography/currency suggests a single shared `ProblemDetail`-based advice for binding/param errors app-wide (CC-2 consolidation candidate).
