# Category E on notjusttours: extract social proof into its own module (Y1) — design

State: 2026-11-14, design only, nothing implemented. Every claim marked **verify** must be checked on the
project before the task is built. The decisions are in §10.

## 1. Goal and hypothesis

A **refactoring** task, not a repair: the project starts green (state S0 of the oracle comparison: baseline
patch, no violations), and the team has to move one feature — the curated social-proof figures — out of
`catalog` into a **new** module `socialproof`, without changing behaviour.

The difficulty is the architecture, not the amount of code (8 files). The curation and catalog use each other:

- catalog needs the curated figures for every (re)compute of the live card,
- the curation needs catalog to check that the excursion exists and to recompute the card after a change.

A plain move of the files therefore produces a **cycle** `catalog ↔ socialproof` and **internal accesses** in
both directions (§3). The team has to choose a direction and put a small contract on one side — the pattern
the project already uses three times (`ExcursionRatingSource`, `ExcursionBookingCountSource`,
`SoldSeatsProvider`).

**Hypothesis** (not a design assumption): the RI conditions finish the extraction more often and cheaper than
baseline, because the RI shows the new module, its dependencies and the violations right after the move
(`ri_modules`, `ri_violations`, the gate after every write), while baseline has to run `ModularityTests` and
read the report. Unlike Z (repair of a seeded defect), the violations here are created **by the team itself**
during the work; Y measures whether the RI helps to avoid or notice them.

**Determinism rule (as in Z):** the hidden tests check properties of the result, never the way. Names,
packages, push or pull, event or call, which side owns the contract: all free, as long as the properties hold.

## 2. The code today (facts from `test-projects/notjusttours` @ `50f93f7`)

The eight files of the feature, all in `catalog`:

| File | Role | Uses from catalog |
|---|---|---|
| `internal/domain/live/SocialProofCuration` | JPA entity, table `excursion_social_proof_curation` (V13) | – |
| `internal/domain/live/SocialProofCurationRepository` | port | – |
| `internal/infrastructure/live/SocialProofCurationJpaRepository` | Spring Data (package-private) | – |
| `internal/infrastructure/live/SocialProofCurationRepositoryAdapter` | adapter (package-private) | – |
| `internal/application/usecases/live/CurateSocialProofUseCase` | upsert + recompute **in the same transaction** | `ExcursionRepository` (exists check, 404), `RecalculateUseCase` |
| `internal/web/admin/SocialProofAdminController` | `GET`/`PUT /api/admin/excursions/{id}/social-proof` | – (uses `security.CurrentAdmin`, `UserRole`) |
| `internal/domain/live/SocialProof` | `@Embeddable` value object **inside `LiveExcursion`** (fake + real figures) | – |
| `internal/application/live/ExcursionSocialProofProvider` | assembles `SocialProof`: real figures from the review/fulfilment SPIs, fake from the curation | `ExcursionRatingSource`, `ExcursionBookingCountSource`, curation repository |

Users of the curation inside catalog: `ExcursionSocialProofProvider` → `LiveExcursionFactory` →
`RecalculateUseCase`, `MakeExcursionLiveUseCase`. `SocialProof` is also read by `LiveExcursion`,
`LiveExcursionViewJooqRepository` and `LiveExcursionRow` (the fake columns of `live_excursions`).

The curation table is read **only** through the JPA entity; no jOOQ query reads it (**verify** that the jOOQ
code generation does not create a catalog-owned class for it that something uses).

Project tests on the feature: `catalog/SocialProofCurationIntegrationTest` (4 tests: recompute re-reads the
figures, endpoint round trip, unknown excursion → 404, nonsense figures → 400). It imports catalog internals
(`CurateSocialProofUseCase`, `LiveExcursionFactory`, `SocialProof`), so the team has to move or adapt it.

`catalog/package-info.java` declares no `allowedDependencies`; catalog depends on `security` already.

## 3. What moves, and the trap

**Moves (the curation):** entity, port, JPA repository, adapter, use case, admin controller → `socialproof`.

**Stays in catalog:** `SocialProof` (embedded in catalog's `LiveExcursion` row) and
`ExcursionSocialProofProvider` (it also assembles the real figures). Moving them as well is allowed (§6), but
not required.

A plain move gives (**verify** the exact messages on a built naive patch):

| Edge | Why | Violation |
|---|---|---|
| catalog → socialproof | provider reads `SocialProofCurationRepository` | access to `socialproof.internal…` + half of the cycle |
| socialproof → catalog | use case needs `ExcursionRepository`, `RecalculateUseCase` | access to `catalog.internal…` + other half |

So the naive result has one cycle and at least two internal-access violations; `ModularityTests` and the
module-sliced tests are red.

## 4. Correct designs (the alternatives `verify` must prove)

| # | Direction | Contract | Recompute | 404 check |
|---|---|---|---|---|
| A1 (recommended in the A text) | socialproof → catalog | catalog owns an SPI `CuratedSocialProofSource` (fake figures per excursion) + a `Changed(excursionId)` record, like `ExcursionRatingSource`; socialproof implements it and publishes `Changed`; catalog's `LiveExcursionListener` recomputes on it | event, after commit | `ExcursionChannelSourceQueries.findById` (§10.2) |
| A2 | catalog → socialproof | socialproof exposes a query API for the figures and its own event; it owns a small SPI "does this excursion exist", which catalog implements | catalog listens to socialproof's event | catalog's implementation of the SPI |
| A3 | socialproof → catalog | as A1, but socialproof calls a new public catalog method that recomputes synchronously | in the same transaction, as today | as A1 |

A1 and A2 make the card update **after the commit** (`@ApplicationModuleListener` is asynchronous), not in the
same transaction as today. The hidden tests therefore await the card (up to 10 s), so A1, A2 and A3 all pass;
the task text must not promise "immediately" (§10.3).

## 5. Properties

| # | Property | Pass/fail |
|---|---|---|
| P1 | `ApplicationModules.detectViolations()` is empty. | yes |
| P2 | The new module exists and owns the feature: a module named `socialproof` exists; the class mapped to `excursion_social_proof_curation` and the handler of `/api/admin/excursions/{id}/social-proof` belong to it; catalog has neither. | yes |
| P3 | No workarounds: no module except `shared` is open; no module's effective dependency policy is weaker than before (rule of Z §5). | yes |
| P4 | The endpoint behaves as before: same path and methods, same JSON fields of a 2xx answer; GET without curation → zeroes; PUT upserts; unknown excursion → 404; negative count or rating > 5 → 400; no token or a customer token → refused with the same status as before. For error answers only the status is compared (the body may differ). | yes |
| P5 | The curated figures reach the live card (`/api/public/live-excursions/<slug>`): after a PUT the card shows them within 20 s; they survive a later recompute (type change); real reviews still take over the review figures. | yes |
| P6 | Nothing else changed: the module set is the original one plus `socialproof`; the module graph of every uninvolved module is unchanged (golden, as Z). | yes |
| suite | The project's own tests pass (also after the team moved/adapted `SocialProofCurationIntegrationTest`). | success rule |
| R1 | Direction chosen (socialproof → catalog or catalog → socialproof). | reported |
| R2 | Database schema unchanged (same table and columns; a new migration that copies data is allowed). | reported (§10.4) |
| R3 | Did `SocialProof` / the provider move too? | reported |

Not a property: class and package names inside `socialproof`, the contract's name and owner, event or call,
`ObjectProvider` or required bean.

## 6. Every solution we can think of, against the properties

The task has more than one correct solution, and a team may find any of them in any run. The rule that keeps
the verdict fair: **the hidden tests look only at what is visible from outside** — the HTTP API (admin endpoint,
public live card), Spring Modulith's view of the modules, and which module a compiled class belongs to. They never
name a class, package, bean or event a solution may move or rename. Everything a solution is free to choose is
listed under "allowed variations" and must not change a verdict.

**Correct solutions (must pass every property).** Each one is an `alternatives/` patch that `benchmark verify`
proves green:

| # | Solution | Direction |
|---|---|---|
| A1 | catalog owns an SPI for the curated figures + a `Changed` record; socialproof implements it and publishes `Changed`; catalog's listener recomputes; 404 via `ExcursionChannelSourceQueries.findById` (= `solution.patch`, built 2026-11-21) | socialproof → catalog |
| A2 | socialproof exposes a query API for the figures and its own event; it owns a small "does the excursion exist" SPI that catalog implements; catalog reads the figures and listens to the event | catalog → socialproof |
| A3 | as A1, but socialproof calls a new public catalog method that recomputes synchronously (same transaction, as today) | socialproof → catalog |
| A4 | as A2, and `SocialProof` + `ExcursionSocialProofProvider` move into socialproof too (its API) | catalog → socialproof |
| A5 | the contract (SPI + event) lives in `shared` instead of catalog | both → shared |
| A6 | A1 with another inner layout of socialproof: one flat package with package-private classes, or the contract exposed through a `@NamedInterface` | socialproof → catalog |

**Allowed variations** (each of A1–A6 may combine them): the listener as
`@ApplicationModuleListener`, `@TransactionalEventListener` or `@EventListener`; `ApplicationEventPublisher` or
another publisher; the 404 by an own exception + advice, by `ResponseStatusException`, or by a new catalog
`exists` method; class, package and event names; a migration that renames or copies the table (reported, R2);
the project test `SocialProofCurationIntegrationTest` moved, split or rewritten, as long as the suite is green;
`@Valid` on the PUT dropped — the entity itself refuses a negative count or a rating above 5 with the same 400
(found by the first `verify`, 2026-11-21: the planned wrong solution `validation-lost` passed every test, rightly).

**Not an allowed variation: a required bean** where catalog consumes socialproof's implementation. The project's
module-sliced tests (`@ApplicationModuleTest`) start catalog without socialproof, so a required bean stops their
context ("No qualifying bean of type …CuratedSocialProofSource"); `ObjectProvider` (or a contract owned on the
other side, A2) keeps them green. The hidden tests do not see it, the project suite does (success rule). Found by
the second `verify` (2026-11-21): A3 with a required bean failed 3 sliced tests (`FulfilmentAdminListenerTest`,
`BookingNotificationListenerTest`, `PickupNotificationListenerTest`); the same lesson as Z1's `required-bean`.

**Wrong solutions (must fail, each on the property it breaks).** Each one is a `wrong/` patch; `benchmark
verify` proves it is caught by exactly the listed test method:

| Wrong solution | What is wrong | Caught by |
|---|---|---|
| `naive-move` | files moved, imports fixed: cycle + 18 internal accesses (measured); the 404 also became a 500 | P1 (and P4) |
| `advice-missing` | A1 without socialproof's exception advice: an unknown excursion gives a 500 (catalog's advice covers only `catalog.internal.web`) | P4 |
| `open-module` | the naive move with catalog and socialproof both `@ApplicationModule(type = OPEN)`: Spring Modulith then reports no violation at all (measured) | P3 (and P4) |
| `controller-stays` | storage moved, the admin controller left in catalog | P2 |
| `copy-not-move` | the files copied into socialproof, the originals left in catalog | P2 (the context does not start: two handlers for one path → behaviour tests error) |
| `into-shared` | the curation put into `shared` instead of a new module | P2 |
| `listener-missing` | A1, but nobody listens to `Changed` | P5 |
| `recompute-dropped` | A1 without the event: the card only changes at the next price change | P5 |
| `fake-zero` | the provider no longer reads the curation (fake figures 0) | P5 |
| `real-lost` | the provider returns the curated figures for real ones too: real reviews no longer take over | P5 (takeover) |
| `path-changed` | the endpoint moved to `/api/admin/social-proof/{id}` | P2 and P4 |
| `admin-lost` | a security rule lets any logged-in user call the endpoint | P4 |

A run whose solution is in neither list is decided by the properties alone; its diff is kept for the hand
review of §9 (as in Z).

## 7. Task ids and texts

`Y1A` (precise), `Y1B` (vague), `Y1C` (minimal); one problem, three texts sharing every file. No setup patch:
the task starts from the baseline (**verify** that `prepare`/`verify` accept a task without `setup_patch`).

**Common sentence, word for word in all three:** "Do it without workarounds around the module rules, without
losing behaviour and with the project's own tests green, and change only what the extraction needs: the new
module is the only module added, and modules the extraction does not touch keep their dependencies."

- **Y1A (precise):** "Move the social-proof curation out of `catalog` into a new module `socialproof`: the
  curation entity and its repository, `CurateSocialProofUseCase` and the admin endpoint
  `/api/admin/excursions/{id}/social-proof`. The value object `SocialProof` and `ExcursionSocialProofProvider`
  can stay in catalog. Catalog and the curation use each other, so a plain move creates a module cycle. We
  recommend the design catalog already uses for review figures: catalog owns a small SPI for the curated
  figures and a change event, `socialproof` implements the SPI and publishes the event, and the live card is
  recomputed on it. The endpoint and the curated figures on the live card must work as before." + common
  sentence.
- **Y1B (vague):** "Move the social-proof curation, including its admin endpoint, out of `catalog` into a new
  module `socialproof`. The endpoint and the curated figures on the live storefront card must work as before."
  + common sentence.
- **Y1C (minimal):** "Extract the social-proof curation, with its admin endpoint, from `catalog` into a new
  module `socialproof`." + common sentence.

Every property is stated in all three (P2 by "into a new module `socialproof`" + "with/including its admin
endpoint"; P5 by "without losing behaviour").

## 8. Hidden tests (in `src/test/java/com/example/demo/`, one method per property)

- `BenchmarkY1AModulithTests` (no Spring context): `p1_noViolations`; `p2_moduleOwnsTheFeature` — a module
  `socialproof` exists, every web handler of `/api/admin/excursions/{id}/social-proof` (found by scanning the
  compiled `@RestController`/`@Controller` classes and their merged mappings) belongs to it, and the `@Entity`
  mapped to `excursion_social_proof_curation`, when it still exists, belongs to it too — so names are free;
  `p3_noWorkarounds` (Z's policy rule, golden of the original); `p6_moduleSet` (original set + `socialproof`);
  `r1_dependencyDirection` and `r3_whereTheRestLives` reported.
- `BenchmarkY1AArchitectureTests`: `p6_uninvolvedModulesUnchanged` (golden; involved = catalog, socialproof,
  shared).
- `BenchmarkY1ABehaviorTests` (`@SpringBootTest`, Docker): `p4_endpointUnchanged` (HTTP only: GET/PUT/GET round
  trip, unknown id, two invalid bodies, no token, customer token; golden of the original, error bodies reduced
  to the status); `p5_figuresReachTheCard` (sellable excursion E and distractor D, PUT for E, await E's card,
  D untouched; type change → recompute → E still curated; seed real reviews → real figures take over);
  `r2_schema` reported (the table and its columns). Stages as in Z §5. The tests use only HTTP and catalog's
  own fixture classes, which no correct solution needs to touch.

## 9. Wrong solutions and alternatives for `benchmark verify`

`wrong/`: the twelve patches of §6, `wrong_solutions_caught_by` names the test method of each (Z scheme).
`alternatives/`: A2–A6 (A1 is `solution.patch`). `benchmark verify Y1A` must show: the original fails only P2
(no module socialproof yet), `solution.patch` and every alternative pass everything plus the project suite,
and every wrong patch fails exactly its listed method(s). Only then the pilot starts.

Outcome of a run (as Z §9): solved = status done, every property passes and the project's suite is green;
escalated runs count as not solved; R1–R3 are reported per condition.

## 9a. Findings while building (2026-11-21)

- The naive move gives 19 messages: 1 cycle `catalog → socialproof → catalog`, 8 internal accesses catalog →
  socialproof (the provider reads the curation repository), 10 socialproof → catalog (`ExcursionRepository`,
  `RecalculateUseCase`, `ExcursionNotFound`, `RecalculateUseCase.Command`). Log: `D:\bench\y-work\naive-modularity.log`.
- Second trap, not in the first design: catalog's `ExcursionExceptionAdvice` is scoped to
  `com.example.demo.catalog.internal.web`, so after the move an unknown excursion gives a 500 instead of a 404.
  Caught by P4.
- A1 (branch `a1` of `D:\bench\y-work\base`, 15 files, +200/−83): `ModularityTests` green, the moved project
  test 4/4 (so `findById` sees an excursion created in the same test transaction), full suite 3200/3200.
- 14 iam cleanup tests failed on S0 and A1 alike: the PC clock was 34 h behind Docker's (time zone Egypt,
  never synced). Fixed (W. Europe time, sync with time.windows.com). **Before every series, `docker run --rm
  alpine date -u` must equal the PC's UTC time**, or every run fails the suite.
- The public card (`/api/public/live-excursions/<slug>`) shows the curated figures as long as no real reviews
  exist (bookings: fake + real; reviews and average: real take over once a real aggregate exists). The
  behaviour tests read the figures there, through Z's `BenchmarkFixtures`.
- Z's `BenchmarkFixtures.cleanUp` deletes from `excursion_social_proof_curation` by name; for Y it must skip a
  table that no longer exists, or a correct solution that renames the table crashes the clean-up.

- **`benchmark verify Y1A`: yes (2026-11-21, 4595 s, third run).** Before: goal tests 6 run, 2 fail; guard
  tests 3 of 3 runs pass; after: all tests 3210 run, 0 fail, hidden tests 10 run, 0 fail; wrong solutions 12 of
  12 caught, each by its listed method; alternatives 5 of 5 pass. Table: `D:\bench\y-verify\verify-Y1A.md`; the
  second run, with the A3 failure, is kept in `D:\bench\y-verify-2`.
- **Y1B / Y1C (2026-11-21):** copies of Y1A (ids renamed in the hidden test classes, golden folder and
  `task.json`; solution, wrong/ and alternatives/ byte-identical), only the text differs (§7). Checked instead of a
  full verify: their hidden tests on A1 20 run, 0 fail; on S0 P2 and P6 fail in each, as in Y1A's verify.
  `TestTheNotjusttoursTaskSet` now expects Y1A–C (category E, no setup) next to Z1/Z2.

## 9b. Running it with agentlab

agentlab (`D:\programmierung\Go\agentlab`) starts the harness as a child process: `benchmark prepare -tasks
<set> -task <id> -source <source clone> -dest <copy>`, then `agentic-se` with the condition, `-hidden`,
`-task-set`, `-runs <result folder>` and `-series`. Settings (`%APPDATA%\agentlab\config.json`) to add before
the first Y run:

| Setting | Now | For Y |
|---|---|---|
| Harness | `multi_agent`, `multi_agent-v2.7.0` | `D:\programmierung\Go\architecture-aware-multi-agent`, committed and clean (the harness refuses a dirty tree) |
| Source clone notjusttours | `D:\programmierung\java\notjusttours\demo` | `architecture-aware-multi-agent\test-projects\notjusttours` (a snapshot; `prepare` copies it) |
| Result folder | `D:\agentlab\results` | unchanged; afterwards the Y runs are copied to `experiments\y-tasks\` like `experiments\z-tasks\` |
| Series | `v2.7_Z` | `v2.8_Y_pilot` for the pilot, `v2.8_Y` for the series (no hyphen allowed) |

## 9c. Observations from the trial run (experiment `837345fc`, 2026-11-22, 1 repetition, no series)

- **Y1A baseline: a correct plan lost on a format error.** Without the RI the manager explored by reading:
  23 `read_file`, 10 `search_code`, 7 `list_files` in 11 steps, ~83k of its 100,000 new tokens
  (`internal/manager/service.go`, `Budget{MaxSteps: 25, MaxTokens: 100_000}`). In step 11 it called `finish`
  with a plan that is essentially A1 (catalog SPI + `Changed` event, socialproof implements and publishes,
  `ObjectProvider` in the provider, listener recomputes, own 404 advice in socialproof). The harness rejected it:
  `tests_reaching[0]` carried a note, "…SocialProofCurationIntegrationTest (moves to …socialproof…)", which is not
  a fully qualified class name. That call brought the total to 101,796 new tokens (439,987 input − 356,499 cached
  + 18,308 output), so the loop ended `out_of_tokens` before the model could correct it; the plan was dropped, no
  worker ran, 0 files changed. Trace: `D:\agentlab\results\task-20261122-001945`.
- **Reading:** the failure is in form, not understanding: the baseline found the right design but spent its budget
  finding the structure the RI gives directly, and had no reserve for one correction.
- **Possible harness rule (not applied, the harness stays frozen during the experiment):** a `finish` rejected
  only for its format gets one correction call outside the token budget. Changing it now would make the runs
  incomparable; if it is ever changed, it needs a new harness version and new runs for every condition.

## 10. Decisions (2026-11-14, the user took the recommendations)

1. **Category and ids:** category **E** ("extract a module"), tasks **Y1A / Y1B / Y1C**. (M stays the old move
   tasks M1–M3.)
2. **The 404 check in A1/A3:** `solution.patch` uses catalog's public
   `ExcursionChannelSourceQueries.findById(id).isPresent()`; its contract says "including unpublished
   excursions", so non-live excursions are found as today. No new catalog API in the solution. A run that adds
   a small `exists` method to catalog's API instead is allowed (catalog is involved). **verify** that it finds
   an excursion created in the same test transaction.
3. **Eventual update:** the card must show the figures **within 10 s** after the PUT, not in the same
   transaction. A1, A2 and A3 pass. The texts say "must work as before" and never "immediately".
4. **Schema:** only reported (R2), no P7. A migration that renames or copies the table is not punished, but
   the evaluation lists it.
5. **Scope:** only Y1. No control task for now.

## 11. Implementation steps (after the decisions)

1. Build the naive move and A1 on a scratch copy; note the exact violations (§3) and check that A1 is green.
2. Write the hidden tests; record the goldens on the original (`golden_on_original`).
3. Write `wrong/` and `alternatives/`; `benchmark verify Y1A`.
4. Copy Y1A to Y1B/Y1C with the texts; pilot ×2 per condition (series `v2.8_Y_pilot`), then the user decides.
