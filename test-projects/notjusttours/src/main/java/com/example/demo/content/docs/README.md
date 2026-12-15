# content — Module Review

_Reviewed 2026-07-25 at commit 1c656a4 (working tree) · 60 files reviewed (+13 test files) · docs-only review, no code changed_

## Purpose

The content module is the storefront CMS. It owns two things: **editable pages** (a `PageContent` aggregate per page key — an ordered list of typed, polymorphic `Section` records persisted as one `jsonb` document, with compiled-in multilingual defaults served until an admin saves an override) and the **FAQ store** (standalone translatable `Faq` entities, seeded at startup, pinned onto pages by id via `FaqSection`). It is called by admins (`/api/admin/pages/**`, `/api/admin/faqs`) and by the Next.js SSR through the shared-key frontend zone (`/api/frontend/pages`, `/api/frontend/faqs`). It publishes `ContentEvent.PageContentSaved` and `FaqEvent.Changed` (module-root sealed events) whose only consumers are its own webhook listeners that bust the frontend's forever-cache; it consumes the media module's root use cases (`UploadMediaUseCase`/`DeleteMediaUseCase`) for section images. There is no draft/preview lifecycle: every admin save is instantly live (per-section `visible` is the only staging tool).

## Current-state map

```
content/
├── ContentEvent.java, FaqEvent.java     # sealed root events (tiny payloads — safe for the 255-char registry)
├── package-info.java                    # documents pages only; FAQ half missing (CC-8)
└── internal/
    ├── application/                     # concrete public @UseCase classes (no root interfaces), @Transactional
    │   ├── SavePageContentUseCase       # wholesale replace, registration allowlist, upsert
    │   ├── Upload/RemovePageImageUseCase# file → media id → JSON slot; calls media root API directly
    │   ├── PageSectionImages            # generic JSON-tree slot editor (well unit-tested)
    │   └── Create/Delete/SetFaqActive…  # FAQ writes; publish FaqEvent.Changed themselves
    ├── domain/
    │   ├── PageContent (+ repo port)    # single-document aggregate, @Version, registerEvent, jsonb sections
    │   ├── faq/                         # Faq entity (jsonb Translated q/a), FaqDefaults (stable UUIDs), port
    │   └── pages/                       # Section (@JsonSubTypes registry), Page, PageDefaults, Image/Link,
    │       ├── homepage/  (8 files)     #   Translations helper; 28 files, ~1,900 lines of which most is
    │       ├── aboutpage/ (8 files)     #   compiled-in 12-language default copy
    │       └── auth/      (5 files)     # 4 auth pages sharing one AuthAside section
    ├── infrastructure/                  # JPA adapters per convention; FaqSeeder; TWO copy-pasted
    │   └── …CacheRevalidationListener   #   webhook listeners (async, after-commit) with no HTTP timeouts
    ├── queries/                         # @Queries handlers reading through the DOMAIN port (no jOOQ/JPQL —
    │   └── PageContent/FaqQueries       #   justified for single-document aggregates); no Caffeine cache
    │                                    #   (deliberate: the SSR caches forever, webhook busts)
    └── web/                             # package-private @RestController, but NO audience sub-packages and
        └── 5 controllers                #   NO module advice; admin PUT binds raw domain Section list
```

## Top 5 priorities

| # | Sev | Finding | Where |
|---|-----|---------|-------|
| 1 | HIGH | [A1 — replaced media is destroyed inside the open transaction; a failed commit loses the live image](./application.md#a1-high-replaced-media-is-destroyed-inside-the-open-transaction) | `content/internal/application/UploadPageImageUseCase.java:51`, `RemovePageImageUseCase.java:37` |
| 2 | MED | [A3 — wholesale PUT leaks media (dropped image ids are never deleted)](./application.md#a3-med-wholesale-put-leaks-media) + [A2 — upload stores the file before validating the slot](./application.md#a2-med-upload-stores-the-file-before-validating-the-slot) | `SavePageContentUseCase.java:29`, `UploadPageImageUseCase.java:42` |
| 3 | MED | Admin-write validation cluster: [A5 — save accepts duplicate/blank keys and sparse payloads that null out copy](./application.md#a5-med-save-accepts-structurally-invalid-pages) · [W1 — FAQ create NPEs into a 500](./queries-web.md#w1-med-faq-create-request-unvalidated--nulls-become-a-500) · [W3 — raw domain binding on PUT](./queries-web.md#w3-med-admin-put-binds-the-raw-domain-section-list) | `SavePageContentUseCase.java:29`, `FaqAdminController.java:53`, `PageContentAdminController.java:49` |
| 4 | MED | [D1 — stored section JSON has no evolution strategy (rename silently drops saved copy; removed subtype breaks the page)](./domain.md#d1-med-stored-section-json-has-no-evolution-strategy) | `pages/Section.java:31` |
| 5 | MED | [A4 — no FAQ edit/reorder; a typo fix forces delete+recreate, changing the id and un-pinning it from pages](./application.md#a4-med-no-way-to-edit-or-reorder-a-faq) | `FaqAdminController.java:46`, `faq/Faq.java:72` |

Honorable mention: [W2 — concurrent admin edits surface as empty 500s (optimistic-lock conflict unmapped)](./queries-web.md#w2-med-optimistic-lock-conflicts-surface-as-empty-500s) and [I1 — revalidation webhooks have no HTTP timeouts](./infrastructure.md#i1-med-revalidation-http-calls-have-no-timeouts).

## Cross-cutting items affecting this module

- **CC-1** — both admin surfaces are path-rule-gated only (`/api/admin/pages/**` in `content/internal/web/PageContentAdminController.java:30`, `/api/admin/faqs` in `FaqAdminController.java:30`); `@CurrentAdmin` supplies the audit id but no `PERM_*`/method security exists. No missing *ownership* check found — page/FAQ content is admin-global, so path gating is sufficient here.
- **CC-2** — no module `@RestControllerAdvice`; three bodyless per-controller handlers discard all detail (`PageContentAdminController.java:54-57`, `PageContentImageController.java:54-62` — which also swallows `PageSectionImages`' precise messages, `FaqAdminController.java:76-79`); unvalidated FAQ create surfaces as a bare NPE 500 (W1); version conflicts as bare 500 (W2).
- **CC-4** — the known `faqs.active` NOT NULL DEFAULT smuggled into dev-only `src/main/resources/schema.sql:24`; jsonb columns `page_contents.sections` (`src/main/resources/db/create.sql:44`) and `faqs.question`/`answer` (`db/create.sql:32`) live under ddl-auto; additionally the *shape inside* `sections` is an unmanaged schema of its own (see D1).
- **CC-6** — the dual-use frontend key committed at `src/main/resources/application-dev.properties:28` both authenticates this module's `/api/frontend/**` reads and signs its revalidation webhooks.
- **CC-7** — 13 test files: 5 `@SpringBootTest` integration (no `@WebMvcTest`) + 8 genuine unit tests (per-section JSON round-trips, `PageSectionImagesTest`, `PageDefaultsTest`) — comparatively strong for a new module. Untested: version-conflict/concurrency paths, validation-failure bodies, the media-orphan paths (A1–A3).
- **CC-8** — `content/package-info.java:1-15` documents only the pages half; the FAQ store (half the module's public surface: `FaqEvent`, `/api/admin/faqs`, `/api/frontend/faqs`) is entirely absent. The web layer also skips the `{admin,storefront}` audience sub-packages other modules use.

## Notes for the root summary

- Four near-identical frontend cache-revalidation listeners now exist (content ×2, currency, language) — worth one shared `FrontendRevalidator` (with timeouts, see I1) in `shared/`.
- Calling media's root-API use cases directly from other modules' application layers is widespread practice (catalog, supplier, geography, transfers, content, …) despite the "sync calls only via `internal/external` Gateways" convention — decide globally which is canon.
- Jackson 3's ignore-unknown-properties default silently drops renamed fields on **every** `@JdbcTypeCode(JSON)` round-trip app-wide, not just content (D1 here is the sharpest instance).
