# Editing saved GetYourGuide drafts

Delivered: 2026-09-09. These actions are available on the product details page at `/admin/getyourguide/{environment}/{productId}`.

## Admin stories delivered

| Admin story | Use-case interface | POST suffix |
|---|---|---|
| I edit translated product title, description and selected media. | EditProductContentUseCase | /content |
| I add an excursion option with meeting-point attendance, one pickup area or a pickup group. | AddDraftOptionUseCase | /options |
| I edit one option's translated wording independently. | EditDraftOptionContentUseCase | /options/{optionId}/content |
| I review and remove an unused draft option. | RemoveDraftOptionUseCase | /options/{optionId}/remove |
| I review replacement titles and split a pickup group into individual area options. | SplitDraftPickupOptionUseCase | /options/{optionId}/split |

## Product rules

- The owner must be DRAFT. Wording edits require a draft child. Removal and splitting additionally require an unconfigured, revision-zero, unlinked draft child without a remote option ID.
- GygProduct owns every mutation. Options have no independent repository. Actual changes update the parent's audit and persistence version; identical content edits leave both unchanged.
- Existing Translated values support all languages and explicit clearing. Title translations allow 300 characters; descriptions allow 30,000.
- Product content edits replace the supplied content. Existing media can be retained even if source lookup fails; newly selected media must belong to a currently mapped excursion. At most 100 media references are allowed.
- Add reuses creation source validation. It accepts a meeting point, one area or a group. Duplicate/overlapping attendance for the same excursion is rejected. A product has at most 100 options.
- Group members must satisfy the existing city, currency and pricing-policy rules. Pickup windows may differ. Highest-price grouping applies the highest selected transfer component to all members; this does not calculate a complete selling price.
- Removal releases attendance membership. Splitting replaces exactly the original group's areas atomically, creates new child/supplier identities, resolves current per-area source rules and preserves every description translation. Replacement titles are editable before saving. Siblings and product content stay intact.
- This delivery supports structural unused-draft checks. Future booking/sales lifecycle handlers must preserve those assumptions and add commitment checks before allowing any previously used option to enter a removable state.

## Action contracts

Prefix: `/api/admin/getyourguide/environments/{environment}/products/{productId}`.

All actions require authenticated ADMIN, the normal API CSRF boundary, an Idempotency-Key and expectedVersion (nonnegative integer). The actor comes from authentication. Success is HTTP 200 with ProductView. Invalid inputs return 400, missing/wrong-environment products return 404, and stale versions, conflicting retry keys or disallowed states return 409.

Bodies:

~~~json
{ "expectedVersion": 2, "content": { "title": { "ENGLISH": "Cairo" }, "description": {}, "mediaIds": [] } }
~~~

Add uses `{expectedVersion, option}`, with the same OptionInput shape as creation: excursionId, areaId or pickupGroup, title and description. A null area without a pickup group means meeting-point attendance.

Option wording uses `{expectedVersion, title, description}`. Removal uses `{expectedVersion}`. Split uses `{expectedVersion, titles: [{areaId, title}]}`, containing each original member exactly once.

The command journal, owner lock, expected-version check and repository save run atomically. Identical retries replay the original saved response before checking today's source or owner state. Changed payloads may not reuse a key. The existing journal table is reused; no migration is needed.

The editor keeps entered values after validation/network errors, prevents duplicate pending submissions, and offers an explicit discard-and-reload action for conflicts. Successful saves refresh both details and the product list.

## Verification

- Backend: 45 tests passed in the selected creation/edit integration, domain, admin controller, dependency-direction and Modulith suites (including both existing classes named GygProductAdminControllerTest).
- Covered stale and simultaneous edits, rollback, retry replay after source changes/removal, key conflicts, media ownership, multilingual wording, sibling identity preservation, overlap and 100-option limits, wrong environment, draft-only restrictions and authorization.
- Frontend: TypeScript, GYG ESLint and all 13 existing GYG tests passed.
- Live browser: new Sandbox product `e605fb01-9dc1-4b1d-b08e-452c55cb83ab` (E2E TEST 07). Created empty, edited EN/DE product content, added El Gouna EUR 5 + Sahl Hasheesh EUR 7 as a highest-price EUR 7 group despite differing windows, edited EN/DE wording, recovered from a rejected 301-character title, selected source image/video, split into two area options with both description translations preserved, removed only El Gouna, verified its area became selectable while Sahl Hasheesh remained unavailable, and added meeting-point attendance. Mutations were performed through the browser against the running local backend/database.
- Follow-up live browser verification passed 20 checks, including a real two-tab stale-version conflict and recovery. See [E2E report](E2E_DRAFT_EDITING_2026-09-09.md). Retry replay remains verified by automated tests; not every failure mode was reproduced in the browser.

## Next delivery

Option configuration: source departure times (one or more starts per day), languages, ticket categories, Managed/FromSource selling prices and booking terms. Then readiness and dated previews, inventory allocation, remote links and sales transitions. Source-change listeners remain deferred. Draft editing does not publish to GetYourGuide.
