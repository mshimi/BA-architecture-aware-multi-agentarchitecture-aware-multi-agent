# excursionref — Module Review
_Reviewed 2026-07-25 at commit 1c656a4 (working tree) · 60 main files + 3 test files reviewed · docs-only review, no code changed_

## Purpose

`excursionref` owns the admin-curated reference data excursions are assembled from: five UUID-identified aggregates — **Category** (translatable name, slug, cover image), **Tag** (English-only, slug), **InfoItem** (translatable phrase typed by `InfoType`), **ReviewPoint** (translatable rating topic, slug, icon) and **BookingField** (reusable checkout field definition: type, options, translatable label/placeholder/help, prefill source). Writes go through one `*UseCase` per aggregate behind `/api/admin/**` controllers; all reads go through the single `ExcursionRefQueries`, served from per-type cached full-`Detail` lists. Consumers: the **catalog** module (classification assignment + validation, storefront name resolution, deactivation reconciliation via `ExcursionRefDeactivationListener`) and the **cart/booking** side (booking-field definitions at checkout), both through anti-corruption gateways holding raw UUIDs only. The module publishes the sealed `ExcursionRefEvent` (a StateChanged + ContentChanged pair per aggregate) and consumes the media module for category cover images. There are no deletes anywhere — references are only deactivated, which the catalog listener reconciles by stripping assignments; orphaned refs by deletion cannot occur.

The module is well-crafted: uniform aggregate/handler/adapter conventions, an exemplary read-side cache boundary, and honest Javadoc almost everywhere. Its two real problems are the data-losing PATCH semantics and the fact that one CRUD design is hand-copied five times across every layer.

## Current-state map

```
excursionref/                          # 18 root files = public API
  CategoryUseCase / TagUseCase / InfoItemUseCase / ReviewPointUseCase / BookingFieldUseCase
  ExcursionRefQueries (28 methods)     # single module reader; Summary/Detail per type; + 3 unpaged
                                       #   canonical-order Detail reads for the console's Arrange view
  ExcursionRefSearch                   # 5 near-identical criteria records + sort enums
  ExcursionRefEvent (sealed, 13 recs)  # State+Content pair per aggregate + 3 batch *Reordered
  ExcursionRefException (sealed)       # 5×NotFound + SlugAlreadyExists + InvalidReorder (422)
  *View ×5 (sealed Summary/Detail)     # + InfoType, BookingFieldType, PrefillSource enums
  package-info.java                    # STALE: says "three aggregates", "one event per aggregate"
  internal/
    application/                       # 5 package-private @UseCase handlers + CoverImages (media flow)
                                       #   + Reorders (the permutation rule of the bulk reorders)
    domain/                            # Slugs + 5 sub-packages; JPA aggregates on AbstractAggregateRoot,
                                       #   plain repo ports; Translated JSON via converter (varchar 4000)
    infrastructure/                    # 5 × (package-private JpaRepository + @Repository adapter)
    queries/                           # 5 JPQL Detail projections (no jOOQ) + ExcursionRefDetailCache
                                       #   (@Cacheable full lists) + AFTER_COMMIT eviction listener
    web/                               # 5 admin-only @RestController (no audience sub-packages,
                                       #   no module advice — per-controller ErrorResponse+handlers ×5,
                                       #   nested request records instead of web/inputs)
```

Tests (`src/test/java/com/example/demo/excursionref/`): 1 `@ApplicationModuleTest` (use-case flows), 1 `@SpringBootTest` MockMvc controller test (gating + happy paths), 1 pure unit test (cache eviction). No coverage of the ~300-line search/sort/page handler, PATCH semantics, or error paths.

## Top 5 priorities

| # | Sev | Finding | Where |
|---|-----|---------|-------|
| 1 | HIGH | PATCH group-replace silently erases omitted fields (SELECT options, placeholder/help/prefill, review-point icon) | [queries-web.md W4](queries-web.md#w4-high-patch-group-replace-silently-erases-omitted-fields) |
| 2 | MED | Missing English translation → unmapped `IllegalStateException` 500 in slug/code derivation | [application.md A1](application.md#a1-med-missing-english-translation-causes-an-unmapped-500) |
| 3 | MED | Media upload runs inside the write transaction; orphaned bytes/row on rollback, connection pinned during slow IO | [application.md A2](application.md#a2-med-synchronous-media-upload-inside-the-write-transaction-orphaned-bytes-on-rollback) |
| 4 | MED | Inconsistent slug stability: Tag re-slugs on rename, Category/ReviewPoint/BookingField freeze theirs — undocumented either way, and slugs are storefront keys | [domain.md D1](domain.md#d1-med-inconsistent-slug-stability-across-aggregates) |
| 5 | MED | One CRUD design hand-copied five times across all layers (25-method reader, 5 search records, 10 infra files, 5 error blocks) — generic reference-type design warranted | [queries-web.md Q1](queries-web.md#q1-med-the-read-side-is-a-five-way-copy-of-one-algorithm) |

Also close behind: sortOrder is write-once with no re-order use case ([application.md A4](application.md#a4-med-sortorder-is-write-once--no-use-case-can-re-order-reference-lists)) and SELECT fields with zero options reaching checkout ([domain.md D2](domain.md#d2-med-a-select-booking-field-with-zero-options-is-representable)).

## Cross-cutting items affecting this module

- **CC-1** — the five admin controllers rely solely on the path rule `/api/admin/**` `hasRole("ADMIN")` (`security/internal/authorization/api/AdminApiRules.java:16`); no `PERM_*`/method security. No ownership dimension exists (pure admin reference data), so exposure is limited to the global role-gating weakness. Evidence: `excursionref/internal/web/CategoryAdminController.java:41`.
- **CC-2** — no module `@RestControllerAdvice`: the `ErrorResponse` record plus 3-4 `@ExceptionHandler`s are duplicated in each of the five controllers (`CategoryAdminController.java:104-124`, `TagAdminController.java:84-104`, `InfoItemAdminController.java:94-109`, `ReviewPointAdminController.java:91-111`, `BookingFieldAdminController.java:100-120`). Notably *better* than the global baseline: `MethodArgumentNotValidException` **is** handled. Still leaking: `IllegalStateException` from `Translated.get` (→ 500, see application.md A1) and `DataIntegrityViolationException` (→ 500, A5/W8).
- **CC-3** — all five list endpoints take `@RequestParam(defaultValue = "20") int size` without `@Max` (`CategoryAdminController.java:60`, `TagAdminController.java:53`, `InfoItemAdminController.java:59`, `ReviewPointAdminController.java:57`, `BookingFieldAdminController.java:62`) — but uniquely, the reader clamps to ≤100 (`ExcursionRefQueriesHandler.java:306`), so the exposure is cosmetic here.
- **CC-4** — the five tables exist only via `ddl-auto` plus hand-maintained `db/create.sql:18-29`; the `unique(slug/code)` constraints and enum CHECKs live nowhere else. Schema-sensitive spots: four `Translated` JSON-in-`varchar(4000)` columns per table family (`name`, `text`, `label`, `placeholder`, `help_text`, `select_options`) with no input length guard (queries-web.md W8), and the nullable `prefill_source` added for old rows (`BookingField.java:60-67`).
- **CC-7** — 3 test files for 60 source files; 2 of 3 need the full Spring context. Untested: `ExcursionRefQueriesHandler` filter/sort/paging (the module's largest logic surface, trivially unit-testable — pure in-memory), `Slugs`, PATCH group semantics (would have caught W4), 404/409/validation error contracts.
- **CC-8** — `excursionref/package-info.java:5` says "Three aggregates" and `:18` "one event per aggregate"; reality is five aggregates (ReviewPoint and BookingField are missing from the module description entirely) and two events per aggregate.
- **CC-9** — orphaned category cover uploads (application.md A2) currently rely on the media sweepers, which are disabled by default.

## Notes for the root summary

- catalog: `ExcursionRefDeactivationListener` subscribes to the whole sealed `ExcursionRefEvent`, so every `ContentChanged` it ignores still writes an `event_publication` row and triggers a no-op async invocation — narrowing the listener (or dropping the `ContentChanged` variants, domain.md D3) halves registry traffic for this event family.
- transferref mirrors this module's per-type design (`TransferRefEvent` has the same State/Content pair shape); any generic reference-type consolidation (queries-web.md Q1) should be designed to cover both modules.
- The `@AuthenticationPrincipal Jwt` usage here (queries-web.md W6) contrasts with `@CurrentAdmin` in content/notification/support/promocode/catalog admin controllers — worth codifying the resolver as the single sanctioned pattern.
- The per-use-case-command validation annotations being unenforced (no `@Validated` on handlers; application.md A3) likely applies to other modules using the same `@UseCase` stereotype — worth a global check.
