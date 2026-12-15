# Product creation browser E2E report

Date: 2026-09-09. Tested against the running local frontend at `http://localhost:3000` and backend at `http://localhost:8080`, using the real local PostgreSQL database and the development admin session.

## Result

All 20 recorded scenario groups passed. No blocking creation failure was found. Six Sandbox drafts were created, containing eight options in total. There is one minor review-screen display observation below.

This was an interactive browser run through the actual UI, not a mocked API run or a reusable automated test suite. Read-only API and database checks supplemented browser assertions. It does not establish exhaustive coverage of every input combination, browser, or concurrency condition.

## Browser coverage

| # | Scenario | Observed result |
|---|---|---|
| 1 | Empty product without title, description, media, or options | Saved as an untitled Sandbox draft with zero options. |
| 2 | Save in progress | Form controls disabled while saving. |
| 3 | Product title over the limit | 301 characters rejected with a validation error. |
| 4 | Product description over the limit | 30,001 characters rejected with a validation error. |
| 5 | Valid boundaries and translation recovery | Corrected to exactly 300/30,000 characters; English and German content saved and verified in PostgreSQL. |
| 6 | Single-excursion creation without an option | Review disabled creation and explained the missing excursion/attendance selection. |
| 7 | Required pickup and duplicate prevention | Cairo offered pickup only. Once its area was added, that area became unavailable for a duplicate option. |
| 8 | Selective content and media copying | Title and description could be copied independently; unchecking cleared the fields. Images could be selected and deselected individually. |
| 9 | Option title over the limit | 301 characters rejected. |
| 10 | Option description over the limit and atomic rejection | 30,001 characters rejected. Product count remained unchanged after rejected submissions. |
| 11 | Valid option boundaries and copy override | Exact 300/30,000 option text saved with an authored product-title override, copied source description, and selected cover only. |
| 12 | Group pricing and split behavior | Village Road + Downtown merged at EUR 3. El Gouna EUR 5 + Sahl Hasheesh EUR 7 were rejected under matching prices, then accepted at EUR 7 under highest price despite different pickup windows. Splitting restored area-specific titles and retained the authored description in both options. |
| 13 | Mixed attendance in one product | Saved two groups, one meeting point, and one single-area option together. Selected only the Dolphin source video; its exact media ID was verified in the saved snapshot. Removing split options released their areas for regrouping. |
| 14 | Double-click submission | Double-clicking Cairo's save produced exactly one product. |
| 15 | Multiple excursions and source removal | One source's option was insufficient, even with a second source selected. Already selected sources were excluded from the dropdown. Removing Safari cleared only its option and preserved shared content and the Horse option translations. Re-adding sources allowed a three-source product to save. |
| 16 | Pickup availability variants and zero amounts | Horse Riding with pickup UNAVAILABLE offered meeting point only. Royal Sea Fishing with OPTIONAL pickup and no areas also offered meeting point only. Safari's zero-price group accepted different pickup windows under matching prices. |
| 17 | Clearing primary source and changing creation method | Removing Paradise cleared copied title, description, media, and its option. Switching creation method cleared newly authored content and returned to Sources. Unsaved reset actions created no records. |
| 18 | Real backend outage and retry | Stopped the verified local backend, submitted, and saw a recoverable save error. Title and description remained intact. Restarted with the captured original command; count was still five before retry. Retrying saved exactly one sixth product. |
| 19 | Persistence verification | PostgreSQL confirmed text limits, German product/option translations, media counts, group policies, original member prices/windows, and the explicitly cleared English description. Group members retained EUR 5 and EUR 7 while the effective price was EUR 7. |
| 20 | List, filters, refresh, and reload | View products displayed new drafts and correct option counts. Untitled fallback worked. Sandbox showed drafts; Certification and Production showed empty states. Refresh and full browser reload retained all six drafts. |

The three creation methods were all saved successfully: EMPTY, FROM_EXCURSION, and FROM_EXCURSIONS. Only Sandbox records were created. No remote GYG listing was created or connected.

## Test data retained

| Product ID | Test purpose | Options |
|---|---|---:|
| `d3addb40-bf11-403c-b7c4-ef3a9d0d3d92` | Completely blank draft, displayed as Untitled draft | 0 |
| `d723fb21-e9ef-49c4-943c-9d944e8a609a` | E2E TEST title/description limits and English/German translations | 0 |
| `cb26a3a7-2caa-4a05-a89b-315516fdc3c5` | E2E TEST 03 Cairo single pickup, copy override, cover, option limits | 1 |
| `8487c2dc-7928-4c8e-9437-a0d83a13eec9` | E2E TEST 04 Dolphin groups, meeting point, single area, video | 4 |
| `8a6edc06-7471-4de1-b4da-117c1f1322fe` | E2E TEST 05 multiple excursions and translations | 3 |
| `40eea8a2-88a5-44af-944c-92bed8064786` | E2E TEST 06 backend outage and retry | 0 |

These are real local drafts and remain available for review. The blank draft intentionally has no test prefix; identify it by its ID. Catalog excursions and transfer rules were not edited. The backend was restored and `/api/me` again returned ADMIN. Existing development authentication settings were retained.

## Minor display observation

After copying Dolphin's English and German description, clearing only English left English as an empty string and retained German. Persistence was correct, but Review still reported **2 description translations**, because it counts map keys, including empty values. If the count is intended to represent completed translations, it should count nonblank values instead. This did not prevent saving or restore the cleared English text.

The 300-character unbroken title wrapped safely in the product list, but produced a tall row. This is a presentation consideration, not a creation failure.

## Coverage gaps

| Scenario | Why it was not established by this browser run |
|---|---|
| Cross-city, unknown-city, or mixed-currency areas inside one group | Available pickup areas all resolved to the same city, and each inspected source used a single transfer currency. Source data was not modified to manufacture invalid fixtures. |
| Missing/deleted excursion, missing transfer rule, or missing media during save | No suitable stale source fixture; modifying catalog data and source-change reactions were outside this run. |
| Maximum 100 options/sources/media and over-limit requests | The catalog had 17 sources and substantially fewer than 100 usable combinations/media per source. The normal UI prevents several malformed combinations. |
| List pagination beyond the first page | Six saved drafts did not exceed the page size of 20. Extra filler products were not created just for pagination. |
| Certification/Production creation | Filters and empty states were checked; saves were restricted to Sandbox. |
| Unauthenticated/non-admin/CSRF rejection | Local development authentication injects ADMIN. This run did not alter the security setup or forge requests. |
| Response lost after a committed save, conflicting idempotency key, multiple tabs/users | Double-click prevention and failure-before-save retry passed, but these do not prove replay after an ambiguous committed response or concurrent clients. |
| Source loading/list loading failures | The outage was exercised during creation submission. It was not separately repeated at every data-loading stage. |
| Every locale, media playback, browser/device and accessibility interaction | English/German editing and source translations were exercised in the desktop in-app browser. This was not a full localization, playback, accessibility, or mobile-browser audit. |
| Option schedules, retail prices, activation, remote publication, source-change listeners | These actions remain outside the implemented draft-creation UI. Pickup group amounts tested here are transfer components, not full GYG selling prices. |

## Evidence

- [Recorded scenario results](evidence/gyg-e2e-results-2026-09-09.json)
- [Final real-browser product-list screenshot](evidence/gyg-e2e-products-2026-09-09.png)

The screenshot captures the visible viewport; the browser accessibility tree and read-only product query confirmed all six rows. No application implementation was changed as part of this testing run.
