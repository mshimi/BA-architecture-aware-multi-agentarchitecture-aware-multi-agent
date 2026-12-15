# geography — Queries & Web Review
_Reviewed 2026-07-25 at commit 1c656a4 (working tree) · 18 files reviewed (10 queries + 8 web) · docs-only review, no code changed_
_Scope: `geography/internal/queries/**`, `geography/internal/web/**`_

> **GEO REFACTOR update (2026-08-25):** `PlaceReadRepository` is GONE — the place search joined every
> other read in memory over the cached details (the stored-`area_id` joins contradicted the hybrid
> dynamic area resolution; see `LocationAncestry`, `GeographyDetailCache.compose`, and
> `docs/integrations/google-places.md` for the Google-backed lookup that now fronts
> `/api/public/places`). Q1's rule survives translated (resolved-ancestry active checks in
> `GeographyQueriesHandler.searchPlaces`); Q3 is obsolete — the in-memory search matches translation
> VALUES, never JSON text. References to `PlaceReadRepository` below are historical.

## Queries

### What's already good
- The cache boundary is a model of the pattern: `GeographyDetailCache` is a separate bean precisely so `@Cacheable` crosses a proxy (documented at `GeographyDetailCache.java:21-25`), one cache per aggregate, and callers treat the lists as immutable — every derivation in `GeographyQueriesHandler` is a fresh stream.
- Cache eviction is **complete**: every aggregate mutation registers an event (checked all five aggregates), and `GeographyCacheEvictionListener.cachesToEvict` (`GeographyCacheEvictionListener.java:48-59`) cascades exactly along the embedded-parent-name dependencies (country → all five caches, city → city+area+location, area → area+location). After-commit timing via `@TransactionalEventListener` gives local read-your-writes without event-publication rows; the node-local limitation is honestly documented.
- `PlaceReadRepository` does the one high-frequency storefront query in the database: a `UNION ALL` with every value bound as a parameter (no injection surface despite the string-assembled SQL), branches emitted only when the scope needs them, and a hard `MAX_LIMIT = 50` (`PlaceReadRepository.java:35, 91`) whatever the caller asks for.
- Paging/size normalization lives in exactly one place (`GeographyQueriesHandler.java:462-468` — page ≥ 0, size clamped to 1..100) and the `page(...)` helper's sealed-view trick (`Detail` passes through, else summarised) is documented where it's used.

### Findings

#### Logic & correctness

##### Q1 [MED] Place picker ignores ancestor active state ✅ Fixed 2026-08-04

> **What landed:** the location branch now requires `l.active and a.active and ci.active and co.active`, the city branch `c.active and co.active` — the joined ancestry was already in the query.
- **Where:** `geography/internal/queries/PlaceReadRepository.java:65, 75`
- **Problem:** The location branch filters only `l.active` and the city branch only `c.active`. Deactivating an area, city or country therefore does **not** remove its hotels from the public storefront picker (`GET /api/public/places`), and cities under a deactivated country keep appearing too. `PlaceSearch`'s Javadoc ("Only active places are returned") and an admin's mental model of deactivation both say otherwise — deactivating a resort town is precisely the moment you want its hotels gone from the picker. The joined ancestry tables are already in the query, so the fix is free.
- **Fix:** Location branch: `where l.active and a.active and ci.active and co.active`; city branch: `where c.active and co.active`.
- **Effort:** S

##### Q2 [LOW] Slug matching is inconsistently case-sensitive ✅ Fixed 2026-08-04

> **What landed:** all five sites use `equalsIgnoreCase` now (`countryBySlug`, the country-slug filters in `searchCities`/`searchSites`, matching the already-tolerant area/city filters).
- **Where:** `geography/internal/queries/GeographyQueriesHandler.java:94, 123, 198, 279, 369`
- **Problem:** `countryBySlug` (94), the country-slug filter in `searchCities` (123) and in `searchSites` (369) use `equals`, while the city-slug filter in `searchAreas` (198) and the area-slug filter in `searchLocations` (279) use `equalsIgnoreCase`. Generated slugs are always lowercase, so the `equals` variants silently return an empty page for `?countrySlug=Egypt` while the other endpoints tolerate it.
- **Fix:** Pick one behavior (lowercasing the input once, then `equals`, is cheapest) and apply it to all five sites.
- **Effort:** S

##### Q3 [LOW] ILIKE over raw JSON matches language keys and unescaped wildcards
- **Where:** `geography/internal/queries/PlaceReadRepository.java:67, 76`
- **Problem:** `name` is the serialized `{"ENGLISH": "...", "GERMAN": "..."}` map, and the search ILIKEs the whole JSON text. Any query that happens to hit a key or JSON punctuation matches *every* row — typing `english`, `german`, or `"` returns the full (capped) list. User-supplied `%`/`_` are also passed through unescaped, so `%` alone matches everything. Harmless at limit 50 but visibly wrong in a type-ahead.
- **Fix:** Match values only — e.g. `exists (select 1 from jsonb_each_text(l.name::jsonb) t where t.value ilike :like)` (name is stored as JSON text, so one cast) — and escape `%`, `_`, `\` in the user query before binding.
- **Effort:** M

#### Organization

##### Q4 [LOW] Read-API record sprawl at the module root
- **Where:** `geography/CountryStats.java`, `CityStats.java`, `AreaStats.java`, `LocationStats.java`, `SiteStats.java`, `Counts.java`, `GeographySearch.java`, `PlaceSearch.java`
- **Problem:** The module root holds 27 files — the largest public surface in the repo — but a grep over all other modules shows the only externally consumed root types are `GeographyQueries`, the four hierarchy `*View`s, `LocationType` and `GeographyEvent`. The five near-identical single-field `*Stats` records plus `Counts` (six files serving only the module's own admin dashboards) and the two search-criteria files exist at root solely because `GeographyQueries` mentions them. That's convention-conformant (everything referenced by a root interface must be public) but needlessly wide.
- **Fix:** Consolidate without changing the API: fold the five stats records + `Counts` into one `GeographyStats` container interface with nested records (6 files → 1), and nest `PlaceSearch` as `GeographySearch.Place` (2 → 1). Root drops from 27 to ~21 files with zero semantic change. Moving admin-only `search*`/`*Stats` methods off the public `GeographyQueries` entirely (into an internal reader the web layer uses) is the bigger cut, but is a real API split — only worth it if the team wants the public interface to reflect actual cross-module use.
- **Effort:** M

#### Performance

##### Q5 [MED] Every by-id/by-slug read is a linear scan of the cached list ✅ Fixed 2026-08-04

> **What landed:** cached `id → Detail` indexes per aggregate (`GeographyDetailCache.*ById`, derived from the cached lists through a self proxy), used by every `*Detail(id)` lookup — `locationSummary(id)` on the booking hot path is O(1) now. The eviction listener clears list + index together along the same cascade. Slug lookups stay linear (tiny lists).
- **Where:** `geography/internal/queries/GeographyQueriesHandler.java:98-100, 169-171, 246-248, 322-324, 391-393`
- **Problem:** `countryDetail`, `cityDetail`, `areaDetail`, `locationDetail` and `siteDetail` all do `cache.xxx().stream().filter(d -> d.id().equals(id)).findFirst()`. Countries and cities are tiny, but `locations` is the hotel catalog — potentially thousands of rows — and `locationSummary(id)` is exactly what the cart, catalog and transfers `GeographyGateway`s call on booking-flow hot paths (e.g. `cart/internal/external/GeographyGateway.java:29`). O(n) per pickup-hotel resolution, several times per cart operation.
- **Fix:** Cache an `id → Detail` map next to each list (either a second `@Cacheable` method deriving the map from the list, or switch the cached value to a small record holding both the ordered list and the index map). Slug lookups (`countryBySlug`) can share the same treatment.
- **Effort:** M

##### Q6 [LOW] Site cache assembly bypasses the country cache and N+1-loads activities ✅ Fixed 2026-08-04

> **What landed:** `sites()` reads the country list through the self proxy (cache hit instead of a re-query per sites-cache miss); the activities `@BatchSize(50)` half had already landed as B5.
- **Where:** `geography/internal/queries/GeographyDetailCache.java:67`, `geography/internal/queries/SiteReadRepository.java:17`, `geography/internal/domain/site/Site.java:63-67`
- **Problem:** On a sites-cache miss, `sites()` calls `countries.findAllDetails()` directly (self-invocation would bypass the proxy, so the already-cached country list is re-queried), and `findAllByOrderBySlugAsc()` hydrates full `Site` entities whose `@ElementCollection(fetch = EAGER)` activities load one extra select per site. Both costs are per-cache-miss only, so this is small — but it's the one read path in the module that touches entities instead of projections.
- **Fix:** Inject `ObjectProvider<GeographyDetailCache>` (or restructure so `sites()` receives the cached country list), and put `@BatchSize` (or a `join fetch` query) on the activities collection.
- **Effort:** S

## Web

### What's already good
- Unusually for this codebase (CC-2), every geography controller maps `MethodArgumentNotValidException` to a 400 with per-field detail (`CountryAdminController.java:128-134` and its five siblings) — nothing silently loses validation info.
- `LocationAdminController.CreateRequest` puts real bounds on coordinates at the edge (`@DecimalMin("-90") @DecimalMax("90")` etc., `LocationAdminController.java:146-147`), and shared i18n constraints (`@RequiredLanguages(REQUIRED)`, `@NoBlankTranslations`) guard every translated name.
- The import endpoint is well-shaped for an admin UI: parse errors and domain skips are merged into one report sorted by spreadsheet row (`AreaLocationsImportController.java:72-77`), and `GET /import/template` hands back a ready workbook whose columns are derived from the currently configured languages, bold headers, sample row and frozen pane included.
- `LocationExcelParser` is tolerant where it should be: header matching is case/punctuation-insensitive with sensible aliases (`lat`, `lon`, `tel`…), fully blank trailing rows are silently skipped (`LocationExcelParser.java:124-128`), malformed workbooks are converted into a clean 400 instead of a POI stack trace (`LocationExcelParser.java:86-89`).

### Findings

#### Logic & correctness

##### W1 [MED] Name inputs have no length cap — oversized names produce 500s ✅ Fixed 2026-08-04

> **What landed:** `@TranslationLength(max = 120)` on every translated name request field, `@Size(max = 120)` on the area name, plus `@Size` bounds on the location address (512, the column) and phone (50) — oversized input is a field-level 400 now.
- **Where:** `geography/internal/web/CountryAdminController.java:146-149`, `CityAdminController.java:154-158`, `LocationAdminController.java:142-150`, `SiteAdminController.java:149-156`, `AreaAdminController.java:128`
- **Problem:** No request record uses `@TranslationLength` (which exists in `shared/domain/i18n`) or `@Size`. The serialized name JSON must fit `varchar(4000)` (`Country.java:39`) and the derived slug must fit `varchar(255)` (`db/create.sql:12`); a 300-character English name yields a >255-char slug and the insert dies with an unmapped `DataIntegrityViolationException` → 500, instead of the field-level 400 every other bad input gets. Area's plain-text name (`@NotBlank`, no `@Size`) has the same slug overflow.
- **Fix:** Add `@TranslationLength(max = 120)` to the translated name fields and `@Size(max = 120)` to the area name in all create/update request records (the use-case command records at module root should carry the same constraints, since commands are the validation contract per convention).
- **Effort:** S

##### W2 [MED] Site create silently defaults missing coordinates to (0, 0) ✅ Fixed 2026-08-04

> **What landed:** `CreateRequest.lat`/`lng` are `@NotNull Double` with the same `@DecimalMin/Max` bounds as locations (an omitted pair is a 400, not the Gulf of Guinea); PATCH rejects a one-sided pair with 400 instead of silently ignoring it.
- **Where:** `geography/internal/web/SiteAdminController.java:154-155, 112-114`
- **Problem:** `CreateRequest.lat`/`lng` are primitive `double`, so a JSON body that omits them deserializes to `0.0/0.0` — a "valid" site in the Gulf of Guinea — with no validation error (the `Coordinates` constructor only range-checks). There are also no `@DecimalMin/Max` bounds, unlike `LocationAdminController`. In PATCH, sending only `lat` is silently ignored (`if (lat != null && lng != null)`) rather than rejected, so a one-sided coordinate edit looks successful but does nothing.
- **Fix:** Make them `@NotNull Double` with the same `@DecimalMin/Max` bounds as locations; in PATCH, return 400 when exactly one of the pair is present.
- **Effort:** S

##### W3 [LOW] Formula cells import their formula text; parser accepts languages the template doesn't offer
- **Where:** `geography/internal/web/LocationExcelParser.java:226, 241-245, 197-210` vs `AreaLocationsImportController.java:83-85`
- **Problem:** `FORMATTER.formatCellValue(cell)` is called without a `FormulaEvaluator`, so a formula cell in a name column imports the literal formula string (`=CONCAT(...)`) as the hotel's name, and in a coordinate column it fails as "invalid latitude `=A2`" instead of using the computed value. Separately, `buildLanguageHeaders` matches **all** `Language` enum values while the template offers only the configured languages — a column for a not-configured language is silently imported.
- **Fix:** Create one `FormulaEvaluator` per workbook and pass it to `formatCellValue`; build the header map from the configured language list (pass it into `parse`) if disabled-language translations are unwanted.
- **Effort:** S

##### W4 [LOW] PATCH endpoints apply changes in separate transactions
- **Where:** `geography/internal/web/CountryAdminController.java:94-102` (same shape: `CityAdminController.java:102-110`, `AreaAdminController.java:90-98`, `LocationAdminController.java:101-112`, `SiteAdminController.java:102-119`)
- **Problem:** A PATCH carrying `{name, active}` runs two (Site: up to five) independent `@Transactional` use-case calls. If a later call fails, the earlier ones stay committed and the client gets an error status that reads as "nothing happened". Low stakes for admin reference data (retry is safe), but the response contract is misleading.
- **Fix:** Either add a composed `update` command per use case (one transaction), or document the sequential-apply semantics on the endpoints.
- **Effort:** M

#### Organization

##### W5 [MED] Raw `@AuthenticationPrincipal Jwt` instead of the app's `@CurrentAdmin` resolver ✅ Fixed 2026-08-04

> **What landed:** all six controllers take `@CurrentAdmin UserRole.AdminRole`; the six `createdBy(Jwt)` copies are replaced by the one package-private `Admins.createdBy` (email, else user id).
- **Where:** `geography/internal/web/CountryAdminController.java:87, 141-144`, `CityAdminController.java:93, 149-152`, `AreaAdminController.java:82, 123-126`, `LocationAdminController.java:92, 137-140`, `SiteAdminController.java:93, 144-147`, `AreaLocationsImportController.java:57, 114-117`
- **Problem:** The codebase convention is principal injection via `@CurrentUser`/`@CurrentAdmin` argument resolvers (never `Principal`/`Authentication`/framework types); catalog, content, language, markup, promocode and support admin controllers all use `@CurrentAdmin`. Geography's six controllers take the framework `Jwt` directly and each duplicates the same private `createdBy(Jwt)` claim-picking helper — six copies of token-shape knowledge that `CurrentPrincipalArgumentResolver` already centralizes.
- **Fix:** Switch to `@CurrentAdmin UserRole.AdminRole admin` and derive `createdBy` from it (add an accessor there if email is needed); delete the six helpers.
- **Effort:** S

##### W6 [MED] No module advice — error handling duplicated six times ✅ Fixed 2026-07-26
- **Where:** `geography/internal/web/CountryAdminController.java:118-139` and equivalents in `CityAdminController.java:126-147`, `AreaAdminController.java:100-121`, `LocationAdminController.java:114-135`, `SiteAdminController.java:121-142`, `AreaLocationsImportController.java:98-112`
- **Problem:** The web-layer convention is a module-scoped `@RestControllerAdvice`; geography instead repeats four `@ExceptionHandler`s and a local `ErrorResponse` record in every controller (~40 duplicated lines × 6, and a seventh `ErrorResponse` clone in the import controller). Divergence has already started: `CountryAdminController` returns code `COUNTRY_NOT_FOUND` while every sibling returns `NOT_FOUND`, and `IsoCodeAlreadyExists` is only mapped in the one controller that can throw it — a future endpoint touching countries elsewhere would 500. This is the module's face of CC-2.
- **Fix:** One package-private `GeographyControllerAdvice` (scoped via `basePackageClasses`) that switches over the sealed `GeographyException` (not-found variants → 404, the two already-exists → 409), plus the shared validation/`IllegalArgumentException` handlers and a single `ErrorResponse`.
- **Effort:** M
- **Fixed as:** `GeographyExceptionAdvice` (`basePackages`, not `basePackageClasses` — matches catalog/transfers). Both latent bugs the finding names are closed: `IsoCodeAlreadyExists` is mapped module-wide, and `COUNTRY_NOT_FOUND` is unified to `NOT_FOUND` (recorded in `API-CHANGES-FOR-FRONTEND.md`) since the mapping is now by failure type, not by which controller caught it. The validation/`IllegalArgumentException` handlers are not re-created here at all — `shared/web` owns both app-wide, and its validation body is a superset of the joined-message one these controllers returned.


#### Readability

##### W7 [LOW] Dangling duplicated Javadoc and unused imports
- **Where:** `geography/internal/web/CityAdminController.java:74`, `AreaAdminController.java:64`, `LocationAdminController.java:74`; unused imports at `AreaAdminController.java:13` (`List`), `LocationAdminController.java:10, 20, 21` (`Language`, `List`, `Map`), `SiteAdminController.java:11, 19, 20` (`Language`, `List`, `Map`)
- **Problem:** Three controllers carry an orphaned one-line Javadoc (`/** {@code ?view=summary|detail} (default detail, …) */`) stranded directly above a *second* Javadoc on `stats()` — it describes the `get()` endpoint further down (where `SiteAdminController.java:84` has it correctly placed) and is dead text where it sits. Three controllers also carry copy-paste imports nothing references.
- **Fix:** Move the stray comments onto the `get()` methods; delete the unused imports.
- **Effort:** S
- **Partly fixed 2026-07-26:** the unused imports are gone — deleting the duplicated handlers (W6) orphaned `Collectors`/`MethodArgumentNotValidException`/`ExceptionHandler` too, and all of them were removed together. The dangling duplicated Javadoc is untouched.
- **✅ Completed 2026-08-04:** the stranded `?view=` Javadoc in the city/area/location controllers now sits on the `get()` endpoints it describes.


#### Security

##### W8 [MED] xlsx import bounded only by the 100 MB global multipart limit ✅ Fixed 2026-08-04

> **What landed:** the endpoint rejects uploads above 5 MB before parsing, and the parser stops beyond 1000 data rows (the import use case enforces the same ceiling — A5). Streaming reads remain future headroom.
- **Where:** `geography/internal/web/AreaLocationsImportController.java:58-67`, `geography/internal/web/LocationExcelParser.java:50`, `src/main/resources/application.properties:45-46`
- **Problem:** The endpoint's only size guard is the app-wide `spring.servlet.multipart.max-file-size=100MB` (sized for media uploads). `new XSSFWorkbook(in)` DOM-loads the entire workbook; POI's built-in zip-bomb ratio check (min inflate ratio 0.01) only rejects >100:1 expansion, so a crafted ~100 MB sheet expanding 50:1 passes the guard and can demand multi-GB heap — a single authenticated admin request can take the instance down. There is also no cap on parsed row count (amplified downstream, see application.md A5). Formula evaluation is not the risk here (formulas are never evaluated today, and POI evaluation is sandboxed); memory is.
- **Fix:** Reject `file.getSize()` above a module cap (e.g. 5 MB) before parsing; have the parser stop with an error beyond N data rows (matching A5's cap); for headroom, consider streaming reads (`XSSFReader`/SAX or poi's `SXSSF` counterpart for reading) instead of the DOM workbook.
- **Effort:** M

## Minor items (uncurated)
- `AreaLocationsImportController.template` ignores its `{areaId}` path variable entirely (`AreaLocationsImportController.java:82`) — the template is area-independent; harmless, but the URL implies per-area content.
- `GeographyPublicController.places` relies on Spring's default type-mismatch handling for bad `scope`/`locationTypes` enum values (no module mapping — generic 400 body, unlike the admin endpoints' structured errors).
- `locationsByArea`/`activeLocationsByArea` and `sitesByCountry` return slug order inherited from the cached list, while the city/area equivalents explicitly re-sort by `sortOrder` — an API-consumer-visible asymmetry worth a Javadoc sentence on `GeographyQueries`.
- The six admin `size` params have no `@Max`, but `normSize` clamps to 100 server-side — see CC-3 in the README.
