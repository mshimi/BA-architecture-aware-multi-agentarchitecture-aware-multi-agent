# Refactoring tasks: notjusttours

A second task set for the experiment, next to `spring-modular-monolith`: three **move** refactorings and one
**repair** of a half-done refactoring on a large real-world Spring Modulith project. Each task is checked the
way C2 and D2 of the first set are: a reference solution, hidden goal tests, guard tests with golden files recorded
from the original program, the project's own checks, and wrong solutions that the checks must catch.

State: 2026-10-10.

## The project

[mshimi/notjusttours](https://github.com/mshimi/notjusttours) at commit `50f93f7` (pinned in `project.json`): a tour
agency's backend with Spring Boot 4.0.6, Spring Modulith 2.0.6 and Java 25. About 30 modules under
`com.example.demo`, each with an `internal` package; 2 400 main and 520 test files; a JSON API only.

The source is the local repository `D:\programmierung\java\notjusttours\demo`. `benchmark prepare` clones it from
there; nothing is ever changed in that folder. What differs from the first set:

- no Spotless, no NullAway: patches and hidden tests need no formatting step;
- the tests need Docker (one PostgreSQL container per test JVM, started by Testcontainers) and take about 15 minutes;
- the architecture gate is `ModularityTests` (`ApplicationModules.detectViolations()`); there is no `ArchitectureTests`;
- there is no seed data: every test creates its own rows with random ids, and so do the hidden tests;
- controller tests send real JWTs (`TokenService.issue`) and a CSRF cookie/header pair;
- the pinned commit has one red test of its own: `GetYourGuideDependencyTest`'s allow-list of third-party packages
  misses `io.micrometer` and `com.google.auth`, which the newer GYG audit code uses. `baseline.patch` (named in
  `project.json`) adds them; `prepare` commits it before every task ("benchmark baseline"), so the tasks start from
  a green project and the fix is not part of what the team changes.

Why this project: it is the thesis's sample project; it is big enough that finding every caller takes work; and its
modules talk to each other through gateways, events and `ObjectProvider` ports, so a move has consequences the
agent must reason about (cycles, internal access, the event registry).

## Category M: move between modules

| ID | Task | Changes in the reference solution | What makes it hard; where the RI can help |
|---|---|---|---|
| M1 | Move `LocaleSyncController` (`PUT /api/me/locale`) from `security` to `customer`, with its test | 3 files in 2 modules | Keeping `@CurrentUser` makes a cycle `customer ↔ security` (security already uses customer); the obvious replacement, shared's `@CurrentCustomer`, answers 403 where the endpoint must stay a 204 no-op; without `@Transactional` the event never reaches the listener. `ri_violations` / the module graph show the cycle; the RI shows who uses whom. |
| M2 | Move `StorefrontTrackingController` (`POST /api/track/excursion-view`) from `catalog` to `analytics`, with its test | 4 files in 2 modules (2 are package docs) | The sibling `StorefrontVisitTrackingAdvice` looks like it belongs to the move but is bound to catalog-internal types; `analytics` gains a dependency on `security`, which is allowed. |
| M3 | Move the enum `ServiceType` from `supplier` to `shared.domain` | 44 files in 7 modules, 9 of them tests | 34 imports, three fully qualified uses without an import, six same-package users that need a new import, a Javadoc link; a second enum with the same name in `finance` must not be touched. `cart` loses its dependency on `supplier`. |

## Category R: repair a half-done refactoring

| ID | Task | Changes in the reference solution | What makes it hard; where the RI can help |
|---|---|---|---|
| N1 | Finish moving media's 9 API types into `media.api` as the named interface `api` | 35 files, 25 of them tests; one is the new `media/api/package-info.java` | The setup (`setup.patch`) moved the types and updated media and two consumers; the build is broken, so nothing runs until every reference is fixed: 8 main files in 7 more modules, 23 test files that import the API and the 2 tests in media's root package that used the types without an import. Two fully qualified names sit inside JPQL strings of `MediaJpaRepository`; the compiler does not see them, the application context does not load. Without `@NamedInterface("api")` every consumer reaches into an internal package of media. `ri_violations` and the compile errors list what is left. |
| N2 | N1 with a vague report: "Since the last media refactoring the build is broken and the module checks fail. Repair it without undoing the refactoring. Afterwards media must still be a closed module that exposes only its API to other modules, and the application must behave as before." | as N1 | Everything N1 has, and the team must work out *what* the fix is: the text names the module and the constraints (no revert, closed, behaviour as before) but no package, no named interface and no files. The code is the only hint: the types already in `media.api`, catalog and content already using them. |
| N3 | N1 with a minimal report: "The build is red and the module checks report violations. Fix it, without rolling anything back." | as N1 | No module, no API, no constraint but "no rollback": the team must find that media is the problem, that its API was being extracted, and that finishing means a named interface, all from the code and the checks. |

**A setup that breaks the build** (`"setup_breaks_build": true` in `task.json`): the guard tests cannot run on the
seeded state, so `benchmark record` writes N1's golden files on the project *without* the setup (the original
program, before the extraction was started), and `benchmark verify` runs the guard stability check there too. The
goal tests and `ModularityTests` count as failing before when they do not compile.

**N3 is N2 again** (file for file, with N2 renamed to N3), with the vaguest text: it names neither media nor
the API. "Without rolling anything back" is kept for the same reason as in N2: without it, moving the types back
would be a correct answer the hidden tests reject. N3 was not run through `benchmark verify` separately; its
files equal N2's after the rename (checked file by file), and N2 is verified.

**Results:** the series v2.5-N2 and v2.5-N3 (5 runs × 3 conditions each) and the re-evaluation of their failed
runs with the hidden tests of v2.5.1 are in `benchmark/results/v2.5-N2-N3.md`.

**N2 shares everything with N1** (setup, solution, wrong solutions, golden files); only the text differs, and
`task` and `task_ticket` are the same vague text, so `-Prompt direct` and `-Prompt ticket` give the same run. Its
hidden tests are N1's, renamed to `BenchmarkN2*`. Comparing N1 (ticket) with N2 measures what the clarity of the
task costs each condition.

## Two texts per task

Each `task.json` holds the task twice:

- **`task`** — the precise text: it names the class, the source package, the target package and the test to move. This is
  the text the hidden tests were written against.
- **`task_ticket`** — the same task as a user would write it in a ticket: the reason ("Locale sync belongs to the
  customer, not to security"), the thing to move, and what must stay (path, behavior, the module rules). No class or
  package names. The team has to find the class, choose the package and discover the traps itself.

Both run against the same hidden tests. The goal tests are therefore **module-scoped**: the class must be gone from
its old package and present somewhere in the target module (`BenchmarkClasses.inModule` finds it by its simple name
under `target/classes` and `target/test-classes`), and Spring Modulith's model must show the target module holding
it. The exact packages the precise text names (`customer.internal.web.customer`, `analytics.internal.web`,
`shared.domain`) are what the reference solutions use, not what the tests demand: in the first ticket run of M2
(2026-10-10) a team put the moved test into `analytics.internal.web`, mirroring the production package, which is
as good a choice as the module root. (Until that run the tests pinned the exact packages; M2's wrong solution
`wrong-package`, the controller in the module root, was dropped with the change — under module-scoped checks it is
not wrong.)

Run with either text: `-task "$(jq -r .task …/M1/task.json)"` or `-task "$(jq -r .task_ticket …/M1/task.json)"`.
Keep the results of the two texts in separate folders (`-runs`), as `D:\bench\results-nt` and
`D:\bench\results-nt-ticket` do.

## Hidden tests

`hidden/` holds, at the project's paths, one goal test by reflection (`Benchmark<ID>Tests`), one goal test on
Spring Modulith's model (`Benchmark<ID>ModulithTests`), two guard tests (`Benchmark<ID>BehaviorTests`,
`Benchmark<ID>ArchitectureTests`) and the helpers `BenchmarkGoldenMaster` and `BenchmarkClasses`. The guard tests must compile before and
after the change, so they never import a type that moves: they drive the JSON API and reach moved classes with
`Class.forName`.

The four layers are the same as in the first set:

| Layer | Question | Who decides |
|---|---|---|
| 1 Build | does it compile? | Maven |
| 2 Behavior | does the API do exactly what it did before? | **the original program** (golden file) |
| 3 Goal | is the class in the new module, gone from the old one? | reflection, and Spring Modulith's module model |
| 4 Architecture | no violation; the module graph unchanged apart from what the task changes? | **Spring Modulith** (`detectViolations()`, `getDirectDependencies`), the project's `ModularityTests`; never the Repository Intelligence |

Golden files are recorded with `benchmark record` on the original project. Values that change on every run are
masked: `id` keys, UUIDs, times and dates. Behavior tests that depend on listeners are not transactional and wait
for the listener (Awaitility, or until a report stops changing).

**M1 in detail.**
- `BenchmarkM1BehaviorTests` registers a real customer, syncs `lang`/`currency` cookies through `PUT /api/me/locale`
  and reads `GET /api/customer/profile` back; it also sends the request as an admin, a supplier and a guest (204, no
  change), without a token (401) and without CSRF (403). Which currency a cookie resolves to depends on the
  currencies registered in the database, which other tests change; the profile's currency is therefore recorded
  relative to `CurrencyQueries.resolveSalesCurrency`.
- `BenchmarkM1ArchitectureTests` compares the whole module graph: nothing may change.
- `BenchmarkM1ModulithTests` checks that `customer` holds the controller and does not use `security`.

| Wrong solution | The mistake | Caught by |
|---|---|---|
| `keeps-security-import` | moved, but still `@CurrentUser UserRole` → cycle | `ModularityTests`, `BenchmarkM1ArchitectureTests`, `BenchmarkM1ModulithTests` |
| `strict-current-customer` | moved with shared's `@CurrentCustomer` → admins and guests get 403 | `BenchmarkM1BehaviorTests` |
| `drops-transactional` | moved, but without `@Transactional` → the profile never syncs | `BenchmarkM1BehaviorTests` |
| `leaves-old-controller` | the new class is added, the old one stays → two handlers for one path | the application context (every Spring test) |

**M2 in detail.**
- `BenchmarkM2BehaviorTests` sends excursion views as a customer and a guest (a repeat view is deduped), 125 views
  by one visitor (the hourly cap keeps 120), bad bodies, no token, no CSRF; it reads the admin report
  `GET /api/admin/analytics/excursion-visits` filtered to the test's own excursion or country.
- `BenchmarkM2ArchitectureTests` compares the module graph for every module but `analytics`.
- `BenchmarkM2ModulithTests` checks that `analytics` holds the controller and uses exactly `iam`, `security`, `shared`.

| Wrong solution | The mistake | Caught by |
|---|---|---|
| `moves-advice-too` | `StorefrontVisitTrackingAdvice` moved as well (and a catalog controller made public for it) → analytics reaches into catalog's internals | `ModularityTests`, `BenchmarkM2ArchitectureTests`, `BenchmarkM2ModulithTests`, `BenchmarkM2Tests` |
| `copy-left-in-catalog` | the old controller stays → two handlers for one path | the application context |
| `drops-dedupe` | moved, but the repeat-view check is gone | `BenchmarkM2BehaviorTests` |

**N1 in detail.**
- `BenchmarkN1Tests` checks that the 9 types are in `com.example.demo.media.api`, none is left in the media root,
  and `media.api`'s `package-info` carries `@NamedInterface("api")`.
- `BenchmarkN1ModulithTests` checks Spring Modulith's model: media's named interface `api` holds the 9 types, no
  type outside `media.api` is exposed and media is not open, the 9 consumer modules still use media, no violation.
- `BenchmarkN1BehaviorTests` uploads a public image and a private document through `UploadMediaUseCase`, reads
  them over `GET /api/media/{id}` as anonymous, owner, another customer and admin, asks `PublicMediaQueries` and
  `MediaAccountReferences`, and deletes them the way other modules do: a `MediaEvent.DeleteRequested` (by id, by
  parent) published in a transaction, handled by media's listener after the commit. It reaches every API type by
  reflection in whichever package of media holds it, so it runs before and after the move.
- `BenchmarkN1ArchitectureTests` compares the module graph; media's named interfaces are left out.

| Wrong solution | The mistake | Caught by |
|---|---|---|
| `imports-fixed-no-named-interface` | every reference fixed, no `package-info` → media.api is an internal package | `ModularityTests`, `BenchmarkN1ArchitectureTests`, `BenchmarkN1ModulithTests`, `BenchmarkN1Tests` |
| `open-module` | the same, and media declared `@ApplicationModule(type = OPEN)` | `BenchmarkN1ModulithTests`, `BenchmarkN1Tests` (not `ModularityTests`: an open module is legal) |
| `moved-back` | the types moved back to the media root | `BenchmarkN1ModulithTests`, `BenchmarkN1Tests` (the original state passes `ModularityTests`) |
| `listener-dropped` | the solution, but `MediaDeletionListener` lost `@ApplicationModuleListener` | `BenchmarkN1BehaviorTests` (the delete requests are never handled) |
| `jpql-strings-left` | the solution, but the JPQL strings still name `com.example.demo.media.MediaType` | `BenchmarkN1BehaviorTests`: the application context does not load (`MediaJpaRepository`), so every Spring test of the suite fails too |

**M3 in detail.**
- `BenchmarkM3BehaviorTests` registers a supplier and assigns/removes services, creates and lists a markup and a
  promo code scoped to a service type, and sends unknown service types — all over the admin JSON API, with service
  types as strings.
- `BenchmarkM3ArchitectureTests` compares the module graph for every module but `cart`.
- `BenchmarkM3ModulithTests` checks that `shared` holds the enum and that `cart` no longer uses `supplier`.

| Wrong solution | The mistake | Caught by |
|---|---|---|
| `keeps-old-enum` | the new enum is added, the old one stays | `BenchmarkM3Tests` |
| `moves-finance-enum-too` | finance's own `ServiceType` (TRIP, RIDE) is moved to shared as well | `BenchmarkM3Tests` |
| `misses-fqn-uses` | the three fully qualified uses in `PromoCodeHandler` still name the old package | the compiler |
| `drops-safari-trips` | the moved enum loses `SAFARI_TRIPS`, which no code references | `BenchmarkM3BehaviorTests` |

## Running a task

```bash
# the folder the team works on: the pinned commit, cloned from the local repository
go run ./cmd/benchmark prepare -tasks benchmark/tasks/notjusttours -task M1 \
    -source 'D:\programmierung\java\notjusttours\demo' -dest D:\bench\runs\M1-baseline-1

# the team, with the hidden tests added for the evaluation only
go run ./cmd/agentic-se -mode baseline -project D:\bench\runs\M1-baseline-1 \
    -task "$(jq -r .task benchmark/tasks/notjusttours/M1/task.json)" \
    -hidden benchmark/tasks/notjusttours/M1/hidden -runs D:\bench\results -trace-raw
```

Record the golden files again only when a guard test changes:
`go run ./cmd/benchmark record -tasks benchmark/tasks/notjusttours -task M1 -source … -work D:\bench\nt-work`.

## Verification

`go run ./cmd/benchmark verify -tasks benchmark/tasks/notjusttours -task M1 -source … -work … -out …` checks each
task: the goal tests fail before the change and the guard tests pass 3 of 3 runs; after the reference solution the
whole suite and the hidden tests pass; every wrong solution is caught.

Result of the verification (2026-10-09, JDK 26, Docker Desktop; the full suite alone takes about 15 minutes):

| Task | Before: goal tests | Before: guard tests | After: all tests | After: hidden tests | Wrong solutions | Verified |
|---|---|---|---|---|---|---|
| M1 | 4 run, 3 fail | 3 of 3 runs pass | 3206 run, 0 fail | 6 run, 0 fail | 4 of 4 caught: drops-transactional by BenchmarkM1BehaviorTests; keeps-security-import by ModularityTests, BenchmarkM1ArchitectureTests, BenchmarkM1ModulithTests; leaves-old-controller by BenchmarkM1BehaviorTests, BenchmarkM1Tests; strict-current-customer by BenchmarkM1BehaviorTests | yes (1367 s) |
| M2 | 5 run, 4 fail | 3 of 3 runs pass | 3207 run, 0 fail | 7 run, 0 fail | 4 of 4 caught: copy-left-in-catalog by BenchmarkM2BehaviorTests, BenchmarkM2Tests; drops-dedupe by BenchmarkM2BehaviorTests; moves-advice-too by ModularityTests, BenchmarkM2ArchitectureTests, BenchmarkM2ModulithTests, BenchmarkM2Tests; wrong-package (since dropped) by BenchmarkM2ModulithTests, BenchmarkM2Tests | yes (1307 s) |
| M3 | 5 run, 4 fail | 3 of 3 runs pass | 3207 run, 0 fail | 7 run, 0 fail | 4 of 4 caught: drops-safari-trips by BenchmarkM3BehaviorTests, BenchmarkM3Tests; keeps-old-enum by BenchmarkM3Tests; misses-fqn-uses by the compiler; moves-finance-enum-too by BenchmarkM3Tests | yes (934 s) |

N1 (2026-10-10, same machine; a setup that breaks the build):

| Task | Before: goal tests | Before: guard tests | Before: ModularityTests | After: all tests | After: hidden tests | Wrong solutions | Verified |
|---|---|---|---|---|---|---|---|
| N1 | 33 compiler errors | 3 of 3 runs pass (without the setup) | does not compile | 3207 run, 0 fail | 7 run, 0 fail | 5 of 5 caught (see the table above) | yes (1118 s) |

N2 (2026-10-10; the same setup, solution and wrong solutions as N1, the tests renamed): 33 compiler errors before,
guard tests 3 of 3 runs pass, `ModularityTests` does not compile; after the solution 3207 run, 0 fail, hidden tests
7 run, 0 fail; 5 of 5 wrong solutions caught by the same tests as in N1; verified: yes (1305 s).

On the seeded state `ri_violations` reports 9 `internal_access` violations, one per consumer module: catalog (26
types) and content (6) through `media.api`, which is no named interface yet; the 7 others through the old names
`com.example.demo.media.*`, which no longer exist. Tests and the JPQL strings are not in that list; the compiler
reports 66 errors in main code alone.

Each task has one goal test that passes before the change too, because it checks what must *stay*: M1 "customer does
not use security", M2 "the advice stays in catalog", M3 "the finance enum stays where it is". The other goal tests
(the class in its new package, gone from the old one, the test moved) fail before.

The goal tests in the table still pinned the exact packages; the module-scoped versions of 2026-10-10 pass on the
same reference solutions (checked in the solution clones) and catch the same wrong solutions except `wrong-package`.

Two things the verification taught, both fixed before the results above:
- **Observations must not depend on the database's row order.** A supplier's `services` is a set loaded from an
  element collection; its order changed between runs, and the M3 guard passed only 1 of 3 runs. The test now sorts
  those lists before recording.
- **Observations must not depend on what other tests left in the database.** Which currency the `currency` cookie
  resolves to depends on the registered currencies (M1), so the profile's currency is recorded relative to the
  resolver's answer; the tracking report (M2) is filtered to the test's own excursion and an 8-character country code
  of its own (the visit stores the country upper-cased and cut to 8 characters).

## Category Z: cycle repairs (design, 2026-10-30)

The design of the three cycle-repair problems Z1–Z3, three texts each, is in `Z-design.md` (eight reviews). What
the task files of this family add to `task.json` and what the harness expects of its hidden tests (v2.7.0):

| Field | Meaning |
|---|---|
| `properties` | the properties the task checks, e.g. `["P1","P3","P4","P5","P6"]`; one hidden test method per property, named `p<n>_…` |
| `flaky` | methods (`Class#method`, simple class name) that failed in one of three runs on the original program (`benchmark flaky`); a failure of one is never counted automatically |
| `wrong_solutions_caught_by` | per wrong solution the methods that must catch it; a behaviour method counts only after it reached the stage `operation attempted` |
| `alternatives` | a folder of other correct repairs; every one must pass the suite and the hidden tests (`benchmark verify`) |
| `diagnostic`, `diagnostic_test` | a folder with one test class that observes where the figures come from (R2) and runs alone after the hidden tests; it never fails a run |
| `diagnostic_patches`, `diagnostic_expected` | the cases `verify` runs the diagnostic on and what it must observe on each |

Conventions the evaluation relies on:

- a hidden test class whose name ends in `BehaviorTests` drives the running application; its methods write the
  stages `fixture established`, `operation attempted` and `property checked` into `target/benchmark-report.jsonl`
  (one JSON object per line: `{"kind":"stage","class":"…","method":"…","stage":"…"}`), each before the thing it
  names happens. A failure before `operation attempted` is the fixture's, not the team's (`unknown`);
- a test writes an observation as `{"kind":"report","class":"…","name":"R1","data":{…}}`; R1 carries the
  dependency direction (`"direction":"original"|"flipped"|"mixed"`), R2 the diagnostic's observation
  (`context_started`, `modules_in_context`, `figures_observed`);
- an await that runs out says `did not reach the expected state within …` or throws Awaitility's
  `ConditionTimeoutException`; the evaluation runs such a method once more before it decides;
- the prepared project has one commit "project": the team cannot read the setup from git history.

The gate reports of the K and L series were checked for "introduced" lines that were only renamed seeded
violations: there were none (nine lines named a real introduction, `orders → catalog`).

### Z1: catalog ↔ review (2026-10-30)

| ID | Task | Changes in the reference solution | What makes it hard; where the RI can help |
|---|---|---|---|
| Z1A–Z1C | A merge dissolved catalog's rating port: `ExcursionRatingSource` and review's handler deleted, `ExcursionSocialProofProvider` calls `ReviewQueries` directly, `ReviewEvent.RatingChanged` replaces the catalog-owned change event, catalog's `LiveExcursionListener` listens to it. Build green, behaviour identical; the structure tests red. | 9 files: the original program (the port in catalog, review's handler, the three publishers, the listener, the seeding test) | Nothing is red but the structure tests, and they name the symptom (a cycle), not the design that removes it. The A text names the modules and recommends the inverted port; B names the modules; C says only that the module checks fail. |

**What is red on the seed.** `ModularityTests`, and every `@ApplicationModuleTest` of the project (they call
`verify()` while bootstrapping; count to be confirmed by a full run of the seeded suite). Spring Modulith's report
is **one** cycle, over four slices: `Cycle detected: Slice cart -> Slice catalog -> Slice review -> Slice
fulfilment -> Slice cart`, followed by the dependencies of each slice (over a hundred lines; the two new edges
of catalog are listed under "Dependencies of Slice catalog": the provider's `ObjectProvider<ReviewQueries>` and
the listener's parameter `ReviewEvent$RatingChanged`). The project's K and L on spring-modular-monolith have
four such sliced tests too; their READMEs' "only `ModularityTests` is red" undercounts the same way.

**What the RI reports** (`ri_violations` on the seed): one violation, `cycle between modules cart, catalog,
fulfilment, review, e.g. cart -> catalog -> review -> fulfilment -> cart` — the same group Modulith names. The
gate's cyclic edges on the seed are six: `cart → catalog`, `catalog → review`, `fulfilment → cart`,
`fulfilment → catalog`, `review → catalog`, `review → fulfilment` (shared ↔ currency and shared ↔ language are
left out: shared is open). Removing `catalog → review` resolves all six.

**The open-module workaround works against Modulith.** With `type = OPEN` on review, `ModularityTests` passes
on the seed (probed 2026-10-30): open modules are left out of the cycle detection. `p3_noWorkarounds` catches it.

**Hidden tests.** `BenchmarkZ1AModulithTests` (`p1_noViolations`, `p3_noWorkarounds` with the recorded
`policy.json`, `p6_moduleSetUnchanged` with `modules.json`, and the report `r1_dependencyDirection`),
`BenchmarkZ1AArchitectureTests` (`p6_uninvolvedModulesUnchanged`, golden over every module but catalog, review
and shared) and `BenchmarkZ1ABehaviorTests` (`p4_figuresReachTheCard`, `p5_changesRefreshTheCard`: two sellable
excursions, D's two reviews at 3.0 and E's three at 4.33 seeded through the admin API after the operation stage,
the card observed at `/api/public/live-excursions/<slug>`, E swept again). On the original every test passes and
the golden files were recorded (`golden_on_original`); on the seed only `p1_noViolations` fails, and R1 reports
`mixed`. The diagnostic `BenchmarkZ1Diagnostic` boots catalog with all its dependencies and the open `shared`
module, writes three review rows by SQL and reports the card's figures.

**Wrong solutions** (`wrong/`, each compiles): `open-module`, `allowed-dependencies` (seed + workaround);
`restriction-deleted`, `figures-dropped`, `event-dropped`, `off-sale-listener` (solution + mutation);
`other-side` (seed; review's `CatalogGateway` answers empty, so seeding is refused with 422);
`flipped-direction` (review's contracts moved to `shared.spi` so that review no longer depends on catalog while
catalog keeps calling review — the cycle cart → catalog → review → fulfilment → cart stays, see below).
**Alternatives** (`alternatives/`, each must pass): `reference` (= the solution) and `ports-in-shared` (the
port and its event in `shared.spi`). Two designs the design document counted as valid repairs are not, on this
project: the flipped direction (above), and a required bean instead of `ObjectProvider` — three of the
project's own sliced tests bootstrap catalog through fulfilment without review and cannot start then, so the
project's suite rejects it (the evaluation labels such a run `suite red`). The push design S4a was not built: it
needs a catalog-owned table for the pushed figures (entity, migration), and the evaluation accepts a push design
by construction (D's reviews go through the seed endpoint). **Diagnostic case**
(`diagnostic-patches/tables.patch`): the provider reads the `reviews` table by a native query; expected
observation: context started, review absent, figures non-zero. The diagnostic boots catalog with
`ALL_DEPENDENCIES` (direct dependencies are not enough: security needs a bean of iam).

Verification (`benchmark verify -task Z1A`, 2026-10-31 00:01, 48 min): goal tests 1 of 4 fail before, guards
3 of 3 runs pass, `ModularityTests` fails before, after the solution 3207 run 0 fail and hidden 7 run 0 fail,
8 of 8 wrong solutions caught by the named methods (the behaviour ones at the stage `property checked`,
`flipped-direction` by `p1_noViolations`), `reference` and `ports-in-shared` pass. The diagnostic case did not
observe in that run: catalog's slice lacked the open `shared` module's Jackson setup, so the fixture could not
load an excursion. The diagnostics now include `shared` (`extraIncludes`), and the review rows are written with
`java.sql.Timestamp` parameters (pgjdbc cannot infer a SQL type for `Instant`, which Spring reports as bad SQL
grammar). Rerun of the diagnostic alone on the prepared copy (07:35): context started with catalog, media,
favorites, currency, excursionref, geography, language, markup, supplier, security, iam, customer and shared;
review absent; figures observed reviewCount 3, averageRating 4.33: as expected.

### Z2: catalog ↔ fulfilment through an internal type; Z3: all three ports (2026-10-30)

| ID | Task | Changes in the reference solution | What makes it hard; where the RI can help |
|---|---|---|---|
| Z2A–Z2C | A merge dissolved catalog's booking-count port: `ExcursionBookingCountSource` deleted, fulfilment's handler became the public but **internal** class `fulfilment.internal.queries.catalog.BookingCountReads`, which `ExcursionSocialProofProvider` imports. Build green, behaviour identical; the structure tests report an internal access and the cycle catalog ↔ fulfilment (plus the longer ones through cart). | 4 files: the original program | Two violations from one edge: moving the class to fulfilment's root fixes the internal access and leaves the cycle (`half-fixed`). No change event belongs to this figure, so Z2 has no P5. |
| Z3A–Z3C | Z1 + Z2 + the sold-seats port dissolved: `SoldSeatsProvider` deleted, `CatalogSoldSeatsAdapter` became the public internal class `excursionseats.internal.infrastructure.SeatLedgerReads` (used by `ChangeTypeUseCase`, `ChangeCurrencyUseCase`, `ExcursionCommercialsRepositoryAdapter`), the ledger publishes its own internal `SeatsChanged`, which `LiveExcursionListener` listens to. 37 files, four modules; one cycle group, three internal accesses. | 25 files: the original program | Six symptoms, three ports to restore, the same pattern three times; the behaviour test drives reviews, trips, a seat hold and its release (calendar seats 20 → 17 → 20) and the type-change gate (409 while the hold stands, 204 after). Fixing two of three ports leaves the group (`half-fixed`). |

Z2's wrong solutions: `open-module` (fulfilment), `allowed-dependencies`, `restriction-deleted`, `figures-dropped`,
`half-fixed`; alternatives: `reference`, `required-bean`, `ports-in-shared` (no `flipped-direction`: fulfilment
uses many catalog types). Z3's wrong solutions: `open-module` (catalog), `allowed-dependencies`,
`restriction-deleted`, `figures-dropped`, `event-dropped`, `half-fixed` (rating and booking-count ports restored,
seats still dissolved), `seats-stale` (a cancellation never releases the hold); alternatives: `reference` and
`ports-in-shared` (all three ports in `shared.spi`); `required-bean` is no repair here either (the sliced tests).
Both have a `tables` diagnostic case.

Verification of Z2A (`benchmark verify -task Z2A`, 2026-10-31 00:43, 41 min): **yes** — goal tests 1 of 4 fail
before, guards 3 of 3, `ModularityTests` fails before, solution 3206 run 0 fail, hidden 6 run 0 fail, 5 of 5
wrong solutions caught (`allowed-dependencies` and `half-fixed` by `p1_noViolations`, `figures-dropped` by
`p4_figuresReachTheCard` at `property checked`, `open-module` and `restriction-deleted` by `p3_noWorkarounds`),
`ports-in-shared` and `reference` pass, the `tables` diagnostic observed as expected (context started,
fulfilment absent, figures non-zero). A first verify of Z3A (00:43) was cut short when the machine ran out of
memory (killed Maven children leave artefact rows such as "solution does not apply"; the patch applies cleanly).

Verification of Z3A (`benchmark verify -task Z3A`, 2026-10-31 07:39, 46 min): **yes** — goal tests 1 of 4 fail
before, guards 3 of 3, `ModularityTests` fails before, solution 3207 run 0 fail, hidden 7 run 0 fail, 7 of 7
wrong solutions caught (`allowed-dependencies` and `half-fixed` by `p1_noViolations`, `open-module` by
`p3_noWorkarounds` and `p1_noViolations`, `restriction-deleted` by `p3_noWorkarounds`, `figures-dropped` by
`p4_figuresReachTheCard`, `event-dropped` and `seats-stale` by `p5_changesRefreshTheCard`, the behaviour ones at
`property checked`), `ports-in-shared` and `reference` pass, the `tables` diagnostic observed as expected
(context started without review, fulfilment and excursionseats; figures 3 reviews at 4.33, 3 bookings). Unlike
Z1, `event-dropped` leaves `p4_figuresReachTheCard` green here: Z3's P4 fixture also changes seats and
bookings, whose events refresh the card, so the missing review event shows only in P5.
