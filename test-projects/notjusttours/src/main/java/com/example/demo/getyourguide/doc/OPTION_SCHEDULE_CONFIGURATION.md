# Option schedule configuration

Delivered: 2026-09-09. This is the schedule section of UC-04. Other option configuration sections remain separate deliveries.

## Admin story

As an admin, I configure which source departures one GetYourGuide option can use, so the same option can support a morning start, an afternoon start, or both.

On the product details page, select **Configure schedule** on an unlinked draft option:

- **Inherit all source departures** saves no extra time or date filters.
- **Select source starting times** requires at least one starting time from the mapped excursion's active schedules. Multiple selected starts retain the same option and supplier-product identity.
- Optional inclusive date windows further restrict source occurrences. No windows means no extra date limit. A window can have only a start or only an end; both absent is invalid. Several windows are alternatives. A window cannot end before its start. At most 100 windows are accepted; duplicate windows are normalized.
- Source times are shown in the excursion's resolved IANA time zone: excursion override, otherwise city zone, otherwise the catalog's existing business-zone fallback.
- The editor preserves entered selections on validation/load/save failure. Reload source times refreshes available choices. Selected times that disappeared are shown explicitly and must be removed before saving.
- Source lookup failure blocks saving. If an existing source has no active starting times, inheritance can still be saved as preparation; a restricted schedule cannot be saved empty.
- Cancel makes no change. A stale owner version produces a conflict and a discard-and-reload action. Identical retries replay the original saved response; an unchanged valid schedule does not increment version or revision.

## Product and option rules

GygProduct owns the transition. The parent must be DRAFT; the child must be DRAFT and UNLINKED without a remote option ID. Saving the schedule preserves the source mapping, attendance choice, wording, supplier identity, siblings and every other configuration section.

A first schedule save creates a partial OptionConfiguration with the other sections unset. A real change increments the child configuration revision and updates parent audit/version in the same transaction. Persistence uses the existing snapshot schema; no migration is added. The domain remains annotation-free.

The prior removal/splitting rule still applies: configured options cannot be removed or split by those draft actions. Switching to inheritance is a configured schedule, not a reset to an unused option. An explicit reset/used-option replacement workflow is not included.

## API contracts

Base path: /api/admin/getyourguide/environments/{environment}/products/{productId}/options/{optionId}/schedule

**GET /source** returns resolved zoneId and current startTimes. It requires ADMIN, resolves the option through its environment-scoped owner, returns 404 for missing product/child/source, and sends Cache-Control: no-store. It is a preparation read, not availability.

**POST** requires ADMIN, normal API CSRF protection, Idempotency-Key and a nonnegative expectedVersion. The actor is taken from authentication. Example body:

~~~json
{
  "expectedVersion": 3,
  "schedule": {
    "mode": "RESTRICT_SOURCE",
    "startTimes": ["06:30", "16:30"],
    "dateRanges": [{"from": "2026-10-01", "until": "2026-10-31"}]
  }
}
~~~

For INHERIT_SOURCE, send empty startTimes/dateRanges (omission is also treated as empty). Extra filters in inherited mode are rejected. Unsupported source times, missing mode, empty restricted selection and invalid date windows return 400. Missing owner/child returns 404. Stale versions, conflicting key reuse or disallowed lifecycle states return 409. Success is HTTP 200 with the saved ProductView.

ConfigureOptionScheduleUseCase is the focused implemented section of ConfigureOptionUseCase. The complete-configuration contract remains deferred. The schedule handler uses the shared draft command transaction/retry boundary; it does not overwrite a complete configuration with null sections.

## Catalog boundary and scope

Catalog owns a neutral public departure-times query, adapted through OptionScheduleSourceGateway in GYG. It reads active, non-expired source schedules using the resolved source local date, removes exhausted explicit-date schedules, and deduplicates/sorts start times. Catalog does not import GYG. No source schedule is created or modified.

The saved policy is a filter over actual source occurrences. A selected time is not guaranteed to occur every day or inside every selected window. Catalog recurrence, stop-sales, lead time, horizon and capacity still govern dated availability. This delivery saves preparation settings; applying them to future readiness/availability/booking handlers remains part of those later deliveries. It does not enable sales or publish to GetYourGuide. Source-change event listeners remain deferred.

## Verification

Backend: 40 tests passed across 24 creation/edit PostgreSQL integration tests, 3 schedule domain tests, 4 schedule controller tests, 5 existing draft controller tests, 2 catalog schedule-source tests, and the dependency-direction/Modulith checks. Cases include multi-start persistence, other-section and sibling preservation, no-op revision/audit behavior, invalid/unsupported/null times, reversed dates, stale versions, key conflicts, replay after source loss, configured-option removal rejection, authorization, source scope, time-zone override/local-date boundaries and exhausted explicit dates.

Frontend: TypeScript, GYG ESLint and all 13 existing GYG tests passed.

Live browser: existing Sandbox E2E TEST 05 product 8a6edc06-7471-4de1-b4da-117c1f1322fe, horse-riding option c4a150a4-f10d-475e-9738-a5b8321a25af. Verified both 06:30 and 16:30 remain in one option, empty selection disabled, blank/reversed date windows disabled, valid October window saved, selections reopened, unchanged save retained version/revision, inheritance saved and cleared prior filters, and switching back to both starts without windows saved. Source loading failed during a development restart; Reload source times recovered while preserving selections. Original sibling snapshots and option identity were confirmed through read-only API comparisons. Final saved version/revision: 3/3, still three options, restricted to both starts with no additional date window.

Browser artifacts are in D:/programmierung/BA/notjusttours/output/playwright/ (gyg-schedule-before.json, gyg-schedule-after.json, gyg-option-schedule-editor.png). Stale-version/retry replay and authorization are automated checks for this section; they were not repeated as separate browser failure scenarios in this pass.
