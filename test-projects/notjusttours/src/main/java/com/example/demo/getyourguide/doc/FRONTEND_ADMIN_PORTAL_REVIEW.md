# Frontend admin portal review

> Historical preparation/review baseline. See [implementation status](IMPLEMENTATION_STATUS.md) for code now delivered and [module rules](MODULE_RULES.md) for the latest owner decisions. Product and option text now uses the existing shared Translated object; the single-locale question is resolved.


Inspected: 2026-09-08. Method: source review; the browser UI was not launched or tested.
Frontend: `D:\programmierung\java\notjusttours frontend`.
Backend: `D:\programmierung\java\notjusttours\demo`.
Both repositories reported `feature/gyg-domain` at the later branch check. Earlier in the review the frontend was on main; no checkout was performed by this documentation task.

## Existing structure

The frontend uses Next.js 16.2.9, React 19.2.4 and TanStack Query 5 (package declarations). The [module conventions](<../../../../../../../../../../notjusttours frontend/src/modules/README.md>) organize frontend modules by backend module name, with thin app routes and public client-safe module exports. Frontend modules do not reproduce backend DDD layers.

The [admin layout](<../../../../../../../../../../notjusttours frontend/src/app/(admin)/layout.tsx>) checks the server session and ADMIN role and supplies the query/session/theme/sidebar providers. Backend authorization still applies to every action. [Central navigation](<../../../../../../../../../../notjusttours frontend/src/app/(admin)/_components/nav.ts>) drives shell navigation; future GYG entries should join that configuration.

[Excursion routes](<../../../../../../../../../../notjusttours frontend/src/app/(admin)/admin/excursions/page.tsx>) delegate to catalog components. [ExcursionDetail](<../../../../../../../../../../notjusttours frontend/src/modules/catalog/components/ExcursionDetail.tsx>) loads detail with React Query and invalidates detail, list and readiness queries after a save. The [detail routing contract](<../../../../../../../../../../notjusttours frontend/src/modules/catalog/components/detail/tabs.ts>) preserves deep links such as `?tab=prices`, `?tab=schedules`, `?tab=transfer` and `?tab=policies`. These are useful destinations for source-owned changes.

No functional `src/modules/getyourguide` module was found. The [GYG patterns showcase](<../../../../../../../../../../notjusttours frontend/src/app/(admin)/admin/showcase/GygPatterns.tsx>) demonstrates reusable controls with throwaway state; it is not a working GYG integration.

## Reuse and adaptation

| Existing source | Application to the planned GYG workflow |
|---|---|
| [ExcursionCombobox](<../../../../../../../../../../notjusttours frontend/src/modules/catalog/components/ExcursionCombobox.tsx>) | Reuse source excursion search/selection through the catalog public module export. Add selection collection/review for several excursions. Load the source detail required for content/transfer choices; list labels are not enough. |
| [RegisterExcursionDialog](<../../../../../../../../../../notjusttours frontend/src/modules/catalog/components/RegisterExcursionDialog.tsx>) | Follow its step-based form, validation feedback, pending-state and toast patterns. GYG requires its own form and draft rules; this dialog creates a catalog excursion. |
| [Dashboard kit](<../../../../../../../../../../notjusttours frontend/src/components/dashboard/index.ts>) | WizardShell, RadioCards, QuestionBlock, ChoiceReveal, CountedInput, ConsequenceDialog and StartTimesEditor are already available. Reuse selectively rather than creating a separate visual system. |
| [Catalog admin API](<../../../../../../../../../../notjusttours frontend/src/modules/catalog/api/admin.ts>) | Existing source selection and catalog edits remain here. Do not use registerExcursion to create a GYG product. |
| [Transfer AreasSection](<../../../../../../../../../../notjusttours frontend/src/modules/catalog/components/tabs/transfer/AreasSection.tsx>) | Existing editor owns area pickup windows and costs. GYG chooses an allowed area/attendance configuration; it should link here for source changes. |
| [Shared HTTP client](<../../../../../../../../../../notjusttours frontend/src/lib/api/http.ts>) | Use apiFetch for credentials, CSRF, API version headers and error handling. GYG-specific idempotency/version headers require an explicit contract; they are not automatically provided by generic fetching. |
| [Catalog request types](<../../../../../../../../../../notjusttours frontend/src/modules/catalog/types/admin.ts>) | Show the current multilingual content and transfer request shapes. Map to the eventual GYG API contract explicitly. |

The frontend [AGENTS.md](<../../../../../../../../../../notjusttours frontend/AGENTS.md>) requires reading the relevant bundled Next.js guides before writing code. This review changes documentation only; follow that requirement when implementing routes/components.

## Proposed creation interaction

1. Choose an empty product, a product from one excursion, or a product from several excursions.
2. For one excursion, select the source, then choose title, description and individual media to copy. All, some or none are valid. Show the resulting editable product content.
3. Select the desired excursion/transfer combinations. For several excursions, collect the selected sources and combinations while the admin authors the common product wording.
4. Review the draft product and option names, sources and attendance. Multiple starting times are configured within an option.
5. Submit one creation command. Preserve input when validation fails and show field/source errors. Keep retry identity stable according to the final idempotency contract.

Do not submit placeholder source prices or silently populate unchecked content. The backend validates current source eligibility, attendance and commercial facts. Source-derived and Managed prices remain per-option choices; the frontend must distinguish inherited values from channel overrides.

The existing catalog registration flow requires fields which a GYG draft may not yet have. Reuse controls and interaction patterns without inheriting those unrelated creation requirements.

## Proposed frontend placement, not created by this task

Follow the existing public-module convention:

```text
src/modules/getyourguide/
  index.ts                  # client-safe public exports
  api/admin.ts              # calls through apiFetch
  types/admin.ts            # agreed request/result/error shapes
  components/               # admin creation and action forms
  hooks/                    # only when useful

src/app/(admin)/admin/getyourguide/
  ...                       # thin route composition after read/navigation decisions
```

Keep global shell components in their current location. Use `server.ts` only if a server-only module boundary is actually needed. Do not deep-import catalog internals from GYG; expose reusable selectors/data through the catalog public API as needed.

## Gaps that affect implementation

- Catalog content is multilingual; the current GYG title and description are scalar values. Agree on locale selection/fallback or a domain change before copying.
- Selective existing-media references need a backend ownership/validation contract. They are not equivalent to uploading new files.
- Existing catalog read APIs help the browser select a source, but do not replace the backend source gateway or authorize client-provided pricing.
- A complete GYG list/detail/readiness experience needs read contracts. Those endpoints remain outside the current action-only planning scope.
- Source change reactions, parent readiness changes and sibling effects still need the separate product stories. UI cache invalidation cannot define those domain rules.

See [admin stories](ADMIN_USER_STORIES.md), [action mapping](ADMIN_ACTION_ENDPOINTS_PLAN.md) and [implementation handoff](IMPLEMENTATION_HANDOFF.md).
