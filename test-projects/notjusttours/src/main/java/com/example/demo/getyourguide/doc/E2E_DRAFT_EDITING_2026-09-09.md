# Saved-draft editing: live browser E2E verification

Date: 2026-09-09. Result: all 20 checks below passed; no application changes were needed during this pass. No subsequent feature implementation was started.

Environment: the running frontend at localhost:3000 and backend at localhost:8080 with the local database and the existing development admin identity. All mutations were performed through the actual admin UI. Read-only API snapshots supplemented browser observations for identities, translations and sibling preservation. No mocked API was used.

Test product: Sandbox `e605fb01-9dc1-4b1d-b08e-452c55cb83ab`, **E2E TEST 07 Draft editing verified**. This pass reused the clearly named test draft from the implementation pass. Initial version: 7 with two options. Final version: 14 with four options.

| # | Browser scenario | Observed result |
|---|---|---|
| 1 | Change product title and media, then Cancel | Original title, two media references and version 7 retained. |
| 2 | Open the same product in two tabs; save the second tab first | Second tab saved description and advanced to version 8. |
| 3 | Submit the first tab's stale edit | Conflict message appeared, Save was disabled, stale text remained in editor, winning content was not overwritten. |
| 4 | Discard edits and reload latest product | Dialog closed and winning description/version 8 appeared. |
| 5 | Save unchanged content | Success without advancing version 8. |
| 6 | Clear English description and deselect all media | Version 9 displayed no English description and zero media. |
| 7 | Switch to German after clearing English | German product title and description remained unchanged. |
| 8 | Open Add option before choosing attendance | Save option remained disabled. |
| 9 | Select the already mapped Dolphin House excursion | Existing Sahl Hasheesh area and meeting-point attendance were disabled. |
| 10 | Select Downtown and Village Road, both EUR 3 | Matching-price preview accepted the pair and displayed EUR 3. Preview-only check; this pair was not saved in this pass. |
| 11 | Select El Gouna EUR 5 and Makadi Bay EUR 7 under matching policy | Mismatch explanation appeared and Add areas was disabled. |
| 12 | Choose highest-price policy and save the group | Version 10 had three options and a saved EUR 7 group. Different 45–75 and 60–90 minute pickup windows were allowed. |
| 13 | Edit saved group wording with a 301-character title | Server validation message appeared and the editor retained its values. |
| 14 | Correct title and add German option description, then save | Version 11 persisted corrected wording and both descriptions. Read-only comparison confirmed the original two siblings were unchanged. |
| 15 | Change a proposed split title and Cancel | Three options and version 11 retained; reopening restored the original suggestion. |
| 16 | Review replacement title and save split | Version 12 had four options. Two fresh child/supplier identities replaced the group; descriptions in English/German and both original siblings were preserved. |
| 17 | Review removal of El Gouna, then Cancel | Four options and version 12 retained. |
| 18 | Confirm removal of El Gouna | Version 13 had three options; only the selected child was removed. |
| 19 | Reopen Add option and re-add El Gouna as a single area | Released El Gouna was selectable; Makadi, Sahl Hasheesh and meeting point remained disabled. Saving produced version 14 with a fresh option identity for the same area. |
| 20 | Full reload, return to product list, reopen details | Version 14 and four options persisted; list also displayed four options. |

## Final postconditions

Read-only assertions passed for version 14, four options, both original sibling snapshots unchanged, removed ID absent, re-added area having a new ID, preserved German product description, cleared English product description, and empty media selection. Split assertions separately verified the replaced group ID was absent, both replacements had fresh IDs and both description translations were preserved.

The test draft intentionally retains these final test edits: English product description and media cleared; the original Sahl Hasheesh and meeting-point options; a split Makadi option with preserved descriptions; and a re-added El Gouna option.

## Evidence and scope

- Browser conflict screenshot: `gyg-edit-e2e-conflict.png`.
- Final details screenshot: `gyg-edit-e2e-final.png`.
- Supplemental read-only snapshots: `gyg-edit-e2e-before.json`, `gyg-edit-e2e-presplit.json`, `gyg-edit-e2e-postsplit.json`, `gyg-edit-e2e-after.json`.
- Artifacts are saved under `D:/programmierung/BA/notjusttours/output/playwright/`.
- The previous implementation pass also exercised adding options to an empty draft, saving selected source image/video, and meeting-point addition through the browser; see DRAFT_EDITING.md.
- This pass does not claim exhaustive failure coverage. Network interruption/retry replay, unauthorized sessions, configured/linked option restrictions, and the 100-option limit were not exercised in this browser pass. Relevant automated coverage is recorded separately in DRAFT_EDITING.md.
