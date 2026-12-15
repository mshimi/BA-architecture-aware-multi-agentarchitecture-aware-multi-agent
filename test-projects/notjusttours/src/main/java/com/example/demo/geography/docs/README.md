# geography — Module Review
_Reviewed 2026-07-25 at commit 1c656a4 (working tree) · 74 files reviewed · docs-only review, no code changed_

## Purpose

The `geography` module owns the administrative place hierarchy — Country → City → Area → Location, plus the country-scoped Site (dive sites/islands) — as five independent aggregates linked by raw parent UUIDs. It is admin-curated reference data: written only through six admin REST surfaces (`/api/admin/{countries,cities,areas,locations,sites}` plus an xlsx bulk import of locations per area), read publicly through one storefront place-picker endpoint (`/api/public/places`), and consumed by the cart, catalog and transfers modules via their `GeographyGateway`s over the single `GeographyQueries` read API. It publishes one coarse `GeographyEvent.*StateChanged` per aggregate on every mutation (consumed by catalog/transfers deactivation-reconciliation listeners and the module's own cache eviction) and consumes the media module (cover-image upload/delete) and language module (import template columns).

## Current-state map

```
geography/                          27 root files — the repo's largest public API
├── *UseCase ×6 (root-interface style), GeographyQueries (single read API),
│   GeographyEvent (sealed, 5 records), GeographyException (sealed, 7 variants),
│   *View ×5 (sealed Summary/Detail) + PlaceView, GeographySearch + PlaceSearch,
│   *Stats ×5 + Counts, LocationType/Sea/Activity enums
│   → only GeographyQueries, 4 *Views, LocationType, GeographyEvent have external consumers (see Q4)
└── internal/
    ├── application/   7 — @UseCase handlers (…Handler style), CoverImages media helper
    ├── domain/        12 — 5 JPA aggregates (AbstractAggregateRoot, static factories,
    │                       registerEvent-per-mutation), plain repository ports, Slugs, Coordinates
    ├── infrastructure/ 10 — 5 × (package-private JpaRepository + @Repository adapter); no caching here
    ├── queries/       10 — NO jOOQ: JPQL constructor projections into *View.Detail, full lists cached
    │                       per aggregate (Caffeine via GeographyDetailCache), everything derived
    │                       in-memory; one native UNION-ALL place search (DB-side, capped 50);
    │                       after-commit cascade cache eviction
    └── web/           8 — package-private @RestControllers; flat (no audience sub-packages;
                            5 admin + 1 public + import controller + xlsx parser);
                            NO module advice — per-controller handlers + 6 ErrorResponse clones;
                            @AuthenticationPrincipal Jwt (not @CurrentAdmin)
```

Tests: 12 classes / ~1,690 lines under `src/test/java/com/example/demo/geography/` — comparatively strong for this codebase (parser, import handler, eviction listener and stats have dedicated tests), though the 7 controller tests are all `@SpringBootTest`.

## Top 5 priorities

| # | Sev | Finding | Where |
|---|-----|---------|-------|
| 1 | MED | Public place picker returns hotels and cities whose area/city/country was deactivated — the active filter doesn't cascade up the ancestry | [Q1](queries-web.md#q1-med-place-picker-ignores-ancestor-active-state) |
| 2 | MED | xlsx bulk import is effectively unbounded: only the global 100 MB multipart cap, DOM-loaded workbook, no row limit — one admin request can exhaust the heap and floods `event_publication` | [W8](queries-web.md#w8-med-xlsx-import-bounded-only-by-the-100-mb-global-multipart-limit) + [A5](application.md#a5-med-bulk-import-is-unbounded--rows-events-and-report-all-scale-with-the-upload) |
| 3 | MED | No length validation on names — a long name overflows the `varchar(255)` slug / `varchar(4000)` name columns and turns into an unmapped 500 | [W1](queries-web.md#w1-med-name-inputs-have-no-length-cap--oversized-names-produce-500s) |
| 4 | MED | Every by-id/by-slug read is an O(n) scan of the cached list — including `locationSummary`, which cart/catalog/transfers gateways call on booking hot paths | [Q5](queries-web.md#q5-med-every-by-idby-slug-read-is-a-linear-scan-of-the-cached-list) |
| 5 | MED | No foreign keys inside the hierarchy: orphaned rows are possible outside the app and would vanish silently through the inner-join read side | [I1](infrastructure.md#i1-med-no-foreign-keys-anywhere-in-the-geography-hierarchy) |

Close behind: [D1](domain.md#d1-med-coordinate-validation-accepts-nan) (NaN coordinates pass validation via the import path), [W2](queries-web.md#w2-med-site-create-silently-defaults-missing-coordinates-to-0-0) (site create silently defaults to 0,0), and the paired convention-drift items [W5](queries-web.md#w5-med-raw-authenticationprincipal-jwt-instead-of-the-apps-currentadmin-resolver)/[W6](queries-web.md#w6-med-no-module-advice--error-handling-duplicated-six-times).

## Cross-cutting items affecting this module

- **CC-1** — All geography admin endpoints rely solely on the `/api/admin/**` → `ROLE_ADMIN` path rule; no `PERM_*` or method security anywhere (e.g. the bulk import at `geography/internal/web/AreaLocationsImportController.java:39` is gated only by its URL prefix). No ownership checks are *missing* — this is global reference data — so no module finding.
- **CC-2** — Six duplicated `ErrorResponse` records and per-controller handler blocks instead of a module advice, with drift already visible: `COUNTRY_NOT_FOUND` (`geography/internal/web/CountryAdminController.java:120`) vs `NOT_FOUND` everywhere else. Geography does *better* than the global pattern on validation (every controller maps `MethodArgumentNotValidException`). Full write-up: queries-web.md W6.
- **CC-3** — All six admin list endpoints take `@RequestParam(defaultValue="20") int size` with no `@Max` (`CountryAdminController.java:63`, `CityAdminController.java:68`, `AreaAdminController.java:58`, `LocationAdminController.java:68`, `SiteAdminController.java:69`), but the reader clamps to 1..100 server-side (`geography/internal/queries/GeographyQueriesHandler.java:467`) — mitigated, not exposed.
- **CC-4** — Uniqueness and hierarchy integrity live in the hand-maintained `db/create.sql` (`:5,11,12,37,51`) under `ddl-auto=update`; no FKs between the five tables (infrastructure.md I1); the `varchar(4000)` JSON name / `varchar(255)` slug pair is the overflow behind queries-web.md W1. `GeographyEvent` payloads are just id + instant, safely under the 255-char `event_publication.serialized_event` limit.
- **CC-7** — 12 test classes incl. real unit tests for the parser, import handler and eviction listener — one of the better-tested modules — but all 7 controller tests are `@SpringBootTest`, no `@WebMvcTest` slices.
- **CC-8** — `geography/package-info.java:2-16` has drifted: it describes a four-level hierarchy and "one write UseCase per aggregate" naming four, omitting the Site aggregate, `SiteUseCase`, `ImportLocationsUseCase`, and the search/stats/place-picker read surface.
- **CC-9** — Media sweepers being disabled by default turns application.md A2's rollback-orphaned cover-image uploads (`geography/internal/application/CoverImages.java:33-41`) into permanent blobs.

## Notes for the root summary

- transfers keeps its `GeographyGateway` under `internal/infrastructure/external` while cart/catalog use `internal/external` — the gateway-location convention is inconsistent across modules.
- `transfers/internal/application/listeners/live/TransferLiveReferenceRefreshListener` subscribes an `@ApplicationModuleListener` to the whole `GeographyEvent` supertype, so every geography mutation (including each row of a bulk import) writes an `event_publication` row for it; narrowing the listener to `AreaStateChanged` would remove the amplification.
- `spring.servlet.multipart.max-file-size=100MB` is a single global knob sized for media uploads but silently applies to every multipart endpoint (it is the only cap on the geography xlsx import); a per-endpoint size-check pattern would help app-wide.
