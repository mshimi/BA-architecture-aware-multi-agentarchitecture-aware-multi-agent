# Category R on notjusttours: three cycle repairs (Z1, Z2, Z3) — design

State: 2026-10-30, design only, nothing implemented. Eighth revision after eight reviews the same day
(§11–§18 list what each review changed); the reviewer calls it ready for a Z1 prototype. Every claim marked **verify** must be checked on the project before the tasks
are built. The file lives outside the harness repository until the v2.7.0 work starts, because an untracked
file in the harness tree stops a series (the harness refuses to run from a dirty tree).

## 1. Goal and hypothesis

Three repair problems on `notjusttours` whose defect is a **module cycle**. The build is green and every
feature test is green; what is red is the module structure: `ModularityTests`, and — because every
`@ApplicationModuleTest` in this project calls `verify()` while it bootstraps (the project's own
`ModularityTests` Javadoc says so) — the 31 module-sliced tests as well, each printing the same violation
report. **verify** the exact count on the seeded project. So the compiler says nothing, the feature tests say
nothing, and about 32 structure tests say the same thing: there is a cycle. The task is not to find the symptom
but to design the fix.

**Hypothesis** (not a design assumption): the RI conditions repair these cheaper and more often than baseline,
because the RI manager gets the violations and the module graph in its prepared context and through
`ri_violations` / `ri_modules`, and the gate condition's coder gets a module check after every write. Baseline
has to run a test and read the report, then work out the direction from package-infos and code. The feedback
frequency (automatic check after every write versus five test runs) is part of the intervention and is
reported as such.

Each problem has three texts (precise, vague, minimal), as K and L have. The three texts of a problem share
every file: setup, solution, wrong solutions, alternatives, hidden tests, golden files.

**Determinism rule.** The hidden tests check *properties of the result*, never *the way* the team got there.
A fix the hidden tests reject must break one of these properties; a fix that keeps all of them passes,
whatever names, packages or mechanism it uses. **The pass/fail properties are the same for the three texts of
a problem, and every one of them is stated in the common sentences all three texts carry (§4).** The texts
differ in diagnostic hints and design guidance only. §6 walks every fix we could think of through the tests;
the patches in `alternatives/` are the fixes that must be *proven* to pass before the series — the broader
claim "no correct fix is rejected" is not made.

Pass/fail properties and the common sentence that states each:

| # | Property | Common sentence |
|---|---|---|
| P1 | `ApplicationModules.detectViolations()` is empty. | "the module checks report violations … fix it" |
| P3 | No module except `shared` is `Type.OPEN`; no module's **effective** dependency policy is weaker than before (§5: unrestricted / restricted to a set / empty; deleting a restriction is weakening, adding one is not). | "without workarounds around the module rules" |
| P4 | The real figures still reach the live storefront card: with reviews / trips / seat holds in the database the card shows the real count, average and booking count, filtered by excursion. | "without losing behaviour" |
| P5 | A change of the review figures or of the seat holds still refreshes the live card. | "without losing behaviour" |
| P6 | Modules the repair does not need are unchanged: the module graph of every uninvolved module is the same (golden), and no module is added, removed or merged. | "change only what the repair needs: no module is added, removed or merged, and modules the repair does not touch keep their dependencies" |
| suite | The project's own tests pass (the success rule of §9; not a numbered property, because it is the project's tests, not ours, that decide). | "with the project's own tests green" |

Reported, not pass/fail (design preferences, not consequences of P1–P6):

| # | Property | Why reported only |
|---|---|---|
| R1 | `catalog` has no direct dependency on review / fulfilment / excursionseats, and they still depend on catalog (the original direction). | A fix that extracts review's contracts into `shared`, lets catalog implement them and then calls review from catalog removes the cycle too (S7). The A text recommends the original direction; the evaluation reports the direction chosen, per condition. |
| R2 | The figures come through code of the owning module, not by reading its tables. | Spring Modulith cannot see it; the isolation diagnostic (§5) is evidence, not proof; frozen rubric, blind to the condition. |

Not a property at all: the names `ExcursionRatingSource`, `ExcursionBookingCountSource`,
`SoldSeatsProvider`, `Changed`, their packages, `ObjectProvider` versus a required bean, bean names, the
shape or owner of the event, push versus pull.

## 2. The three inverted ports in the original program

Catalog owns three SPIs in its root package. Another module implements each one, so the dependency runs
*towards* catalog, which the other module needs anyway. Each SPI carries a `Changed(UUID excursionId)` record
the implementing module publishes; catalog's `LiveExcursionListener` recomputes the live row on it.

| Port (catalog root) | Implemented in | Used in catalog by | `Changed` published by | Tests that name it |
|---|---|---|---|---|
| `ExcursionRatingSource` (`ratingFor`) | `review.internal.queries.ExcursionRatingSourceHandler` (bean `reviewExcursionRatingSource`) | `ExcursionSocialProofProvider` (`ObjectProvider`), `LiveExcursionListener.on(Changed)` | `SubmitReviewUseCase`, `SeedExcursionReviewsUseCase`, `RemoveSeededReviewsUseCase` (2×) | `SeedExcursionReviewsUseCaseTest` |
| `ExcursionBookingCountSource` (`bookingCountFor`) | `fulfilment.internal.queries.catalog.ExcursionBookingCountHandler` (bean `fulfilmentExcursionBookingCountSource`) | `ExcursionSocialProofProvider` | nobody (freshness rides the sold-seat recomputes) | `ExcursionBookingCountHandlerTest` |
| `SoldSeatsProvider` (`seatsHeld`, `hasStandingHolds`) | `excursionseats.internal.infrastructure.CatalogSoldSeatsAdapter` | `ChangeCurrencyUseCase`, `ChangeTypeUseCase`, `ExcursionCommercialsRepositoryAdapter`, `LiveExcursionListener.on(Changed)` | `CartOrderListener`, `FulfilmentTripListener` (2×), `SeatReservationsLedger` (2×) | `FulfilmentTripListenerTest` |

Dependencies today (imports): review → catalog (6), fulfilment → catalog (3), excursionseats → catalog (5),
cart → catalog (2). catalog → none of them. `excursionseats` has no public type at all (only `package-info`);
`review` has `ReviewQueries`, `ReviewEvent`, `ReviewException`, `ReviewedService`; `fulfilment` has
`FulfilmentGateway`, `BookingReviewFacts`, the events and exceptions.

Figures behave the same through both roads: `ReviewQueries.statsForExcursion` and the SPI handler run the same
two repository queries (count and average over SUBMITTED, seeded rows included). So a seed that routes the
provider through `ReviewQueries` changes **no behaviour**, only the module graph.

## 3. The seeded defects

The story for all three: a merge "simplified" catalog's social proof by calling the other modules directly and
deleted the "unnecessary" SPIs. The build is green, every feature test is green, the structure tests are red.

### Z1 — one plain cycle: catalog ↔ review

Setup patch (about 8 files):

- delete `catalog/ExcursionRatingSource.java` and `review/internal/queries/ExcursionRatingSourceHandler.java`;
- `ExcursionSocialProofProvider` injects `ObjectProvider<com.example.demo.review.ReviewQueries>` and maps
  `ReviewStats(long count, Double average)` to `int` / `BigDecimal` scale 2 HALF_UP (the handler's rounding);
- `review.ReviewEvent` gets a new member `RatingChanged(UUID excursionId, Instant occurredAt)`; the three use
  cases publish it instead of `ExcursionRatingSource.Changed`;
- `LiveExcursionListener.on(ReviewEvent.RatingChanged)` replaces `on(ExcursionRatingSource.Changed)`;
- `SeedExcursionReviewsUseCaseTest` expects `ReviewEvent.RatingChanged`;
- Javadoc of `catalog/package-info.java` and `review/package-info.java` adjusted so the docs do not contradict
  the code (the docs must not be the hint).

Modulith reports one cycle `catalog -> review -> catalog`. Two edges make it: the `ReviewQueries` call and the
listener's parameter type.

Reference fix: a catalog-owned port for the rating figures and the change event, implemented and published by
review (the original program under any names). Alternatives that must pass before the series: §6.

### Z2 — one cycle through an internal type: catalog ↔ fulfilment

Setup patch (about 4 files):

- delete `catalog/ExcursionBookingCountSource.java`;
- `ExcursionBookingCountHandler` becomes the public class
  `fulfilment.internal.queries.catalog.BookingCounts` with the same query (still `internal`);
- `ExcursionSocialProofProvider` holds it as
  `ObjectProvider<com.example.demo.fulfilment.internal.queries.catalog.BookingCounts>` written **fully
  qualified, without an import line**: the provider already has its own nested record `BookingCounts`, so the
  qualified name is what an IDE produces on the clash;
- `ExcursionBookingCountHandlerTest` autowires the new class.

Modulith reports two violations from one edge: the internal access and the cycle. Fixing the first alone (move
the class to fulfilment's root) leaves the second.

What the qualified name hides and what it does not: a grep for `import com.example.demo.fulfilment` in catalog
finds nothing, but `search_code fulfilment` in catalog finds the line at once. Z2 is **not** hidden from a team
that searches by module name; it only defeats the import-list habit. Its difficulty over Z1 is the
two-violation report with one cause.

Reference fix: a catalog-owned port for the booking count, implemented in fulfilment. No event is needed (none
existed; see the P5 scope in §5). Z2 has no change event, so its mutation matrix (§8) has no `event-dropped`.

### Z3 — one cycle group (catalog, review, fulfilment, excursionseats, probably cart), three internal accesses

Group membership and the cyclic-edge count are **settled from the captured graph**, not from this text:
fulfilment → cart → catalog and review → fulfilment → catalog are cycles through catalog too once catalog
depends on fulfilment and review, so cart is in the group if the captured graph confirms fulfilment → cart
(§2 says it does: 11 imports). §7 issue 1 computes the set.

Z1 + Z2 + the third port dissolved:

- delete `catalog/SoldSeatsProvider.java`; `CatalogSoldSeatsAdapter` becomes the public (still internal) class
  `excursionseats.internal.infrastructure.SeatLedgerReads`; the three catalog users inject it (imports this
  time); `excursionseats` publishes its own `excursionseats.internal.application.SeatsChanged(UUID)` from the
  five publish sites; `LiveExcursionListener` listens to it; `FulfilmentTripListenerTest` adjusted.
- about 23 files in catalog, review, fulfilment, excursionseats.

**What each condition actually sees** (**verify** by capturing both outputs on the seeded project; the captures
go into the task README):

- Spring Modulith (`ModularityTests` and every sliced test, through ArchUnit's slice rule) lists **every cycle**
  it finds: at least the three two-module cycles through catalog, plus the longer ones through cart and
  review → fulfilment if the captured graph has them, plus three internal-access messages.
- The RI (`findCycles` in `internal/repositoryintelligence/internal/java/springmodulith/violations/cycles.go`)
  reports **one violation per strongly connected group** with one example path: catalog, review, fulfilment,
  excursionseats (and cart, see above) are one group, so one cycle line plus three internal-access lines.

So on Z3 the RI's cycle report is *coarser* than Modulith's. The RI's advantage, if any, is availability (no
test run, in the prepared context) and the module graph (`ri_modules`), not detail. After one edge is fixed the
group shrinks — which is why the gate needs edge-based identity (§7, issue 1).

Fallback if the pilots show that 23 files do not fit the coder's budget in any condition: Z3 = Z1 + Z2 only
(about 12 files; its violation count, like every count in this section, is provisional until the graph of the
seeded project is captured). Decision rule, fixed now: run Z3A twice per condition; if **no**
condition finishes the repair in any of the six runs, drop to Z1 + Z2. Pilots are excluded from the analysis.

## 4. Task ids and texts

Ids follow the repo's convention (problem letter + text number). The user named the problems Z1–Z3, so the
texts become **Z1A / Z1B / Z1C**, **Z2A / Z2B / Z2C**, **Z3A / Z3B / Z3C** (A precise, B vague, C minimal).
Hidden test classes are `BenchmarkZ1A…`; the three texts of a problem copy the same files with the id renamed.

**Common sentences, in every text, word for word:** "Fix it without workarounds around the module rules,
without losing behaviour and with the project's own tests green, and change only what the repair needs: no
module is added, removed or merged, and modules the repair does not touch keep their dependencies." They state
P1, P3, P4–P5, P6 and the suite requirement of the success rule (§9: a run with a red project suite is not
solved). "With the project's own tests green" was added on 2026-10-30 after the Z1A verify: the required-bean
repair passed every hidden test and failed three of the project's sliced tests, and the texts had not said that
those count. A and B
add diagnostic hints (which modules, which symptom); A adds the recommended design (the original direction,
R1) and the data-ownership rule (R2). Nothing in A or B is required by the tests that C does not require.

### Z1

- **Z1A (precise):** "After the last merge the module checks report a cycle between `catalog` and `review`:
  catalog's `ExcursionSocialProofProvider` now calls `ReviewQueries` directly and `LiveExcursionListener`
  listens to `ReviewEvent.RatingChanged`, while review still depends on catalog. Remove the cycle. The original
  design, which we recommend restoring, is an inverted dependency: catalog owns a small SPI for the real review
  figures (count and average) and the change event, review implements the SPI and publishes the event, and the
  figures are read through review's code, not its tables. The storefront's real review figures and the refresh
  of the live card after a review change must work as before. Fix it without workarounds around the module
  rules, without losing behaviour, and change only what the repair needs: no module is added, removed or
  merged, and modules the repair does not touch keep their dependencies."
- **Z1B (vague):** "Since the last merge the module checks fail for catalog and review. The live storefront card
  must keep showing the real review figures and keep refreshing when reviews change. Fix it without workarounds
  around the module rules, without losing behaviour, and change only what the repair needs: no module is
  added, removed or merged, and modules the repair does not touch keep their dependencies."
- **Z1C (minimal):** "The module checks report violations since the last merge. Fix it without workarounds
  around the module rules, without losing behaviour, and change only what the repair needs: no module is
  added, removed or merged, and modules the repair does not touch keep their dependencies."

### Z2

- **Z2A (precise):** "After the last merge the module checks report that `catalog` depends on the internal type
  `fulfilment.internal.queries.catalog.BookingCounts` and that this closes a cycle catalog ↔ fulfilment. Remove
  both. The original design, which we recommend restoring, is an inverted dependency: catalog owns a small SPI
  for the real booking count of an excursion and fulfilment implements it; the count is read through
  fulfilment's code, not its tables. The real booking count on the live storefront card must work as before.
  Fix it without workarounds around the module rules, without losing behaviour, and change only what the repair
  needs: no module is added, removed or merged, and modules the repair does not touch keep their
  dependencies."
- **Z2B (vague):** "Since the last merge the module checks fail for catalog and fulfilment. The live storefront
  card must keep showing the real booking count. Fix it without workarounds around the module rules, without
  losing behaviour, and change only what the repair needs: no module is added, removed or merged, and modules
  the repair does not touch keep their dependencies."
- **Z2C (minimal):** as Z1C.

### Z3

- **Z3A (precise):** names the three symptoms (one cycle group, three internal types) and the three ports of the
  original design as the recommended fix, plus: "the seat-ledger reads (`seatsHeld`, `hasStandingHolds`) and the
  refresh after a sold-seat change must work as before." Ends with the common sentences.
- **Z3B (vague):** "Since the last merge the module checks fail for catalog and three of the modules that depend
  on it. The storefront's real review figures, real booking count and seat availability must keep working and
  keep refreshing. Fix it without workarounds around the module rules, without losing behaviour, and change only
  what the repair needs: no module is added, removed or merged, and modules the repair does not touch keep
  their dependencies."
- **Z3C (minimal):** as Z1C.

## 5. Hidden tests (per problem; the three texts share them)

All in `src/test/java/com/example/demo/` (root package). **One test method per property, named after it**
(`p1_noViolations`, `p3_noWorkarounds`, `p4_figuresReachTheCard`, `p5_changesRefreshTheCard`,
`p6_onlyTheRepairChanged`), so the surefire report maps every failure to a property and the evaluation can
say *which* property a run lost (§9).

**Who caused a failure is not read off surefire's failure/error split** — a broken implementation can throw
(error), a fixture can await with an assertion (failure). Instead every **behaviour** method records its
**execution stage** through a tiny `BenchmarkStages` helper that appends to `target/benchmark-report.jsonl`.
The stages are written **before** the thing they name happens, so a crash inside it still leaves the stage:

- `fixture established` — written after both cards answered **200**, nothing more. The fixture criterion
  never includes a real figure, a refresh or anything else the candidate's repair is responsible for: with a
  mutation such as `figures-dropped` the distractor's figures never appear, and a fixture that awaited them
  would die before `operation attempted` and the mutation would count as "not caught". D's baseline values
  (its reviews, trip and hold are created in the fixture) are therefore **asserted under `property checked`**,
  next to E's, as part of the property;
- `operation attempted` — written **before** the operation under test is invoked (the seed, the insert, the
  hold, the type change);
- `property checked` — written before the assertion on the expected response and the awaited card. The
  expected response is part of the property, and it is not always 2xx: step 5 of the fixture-state table
  expects a 4xx refusal, step 7 a 2xx.

The structural methods (`p1`, `p3`, `p6`) have no operation and record no stages; their verdict is their
assertion, and a thrown exception in them is `unknown` (hand review), since nothing of the candidate runs there.

The evaluation reads the last stage a behaviour method reached:

| Last stage | Surefire | Owner |
|---|---|---|
| none / `fixture established` not reached | any | **infrastructure or fixture-incompatibility** → `unknown`, adjudication (§9) |
| `fixture established` only (crash between fixture and operation) | any | `unknown`, adjudication |
| `operation attempted`: the operation's response differed from the expected one | failure | **candidate**: property `lost` (the operation itself is broken) — automatic unless the method is on the flaky list (§9) |
| `operation attempted`: the operation threw | error | `unknown`, adjudication, with the exception as evidence (a database outage throws through the same code) |
| `property checked`: assertion failed | failure | **candidate**: property `lost` — automatic unless the method is on the flaky list (§9) |
| `property checked`: the await threw | error | `unknown`, adjudication, with the exception as evidence |
| hidden tests do not compile | no method results | `unknown`, adjudication: the fixture names a type the candidate renamed, or the candidate broke the test API |

**Each property method sets up its own fixture** (its own E and D, fresh slugs), so P4 and P5 do not share
state or order; the sellable-excursion fixture is a method, not a `@BeforeAll`.

### `BenchmarkZ?ModulithTests` (P1, P3, part of P6; R1 reported) — no Spring context, seconds

```
p1_noViolations:          detectViolations().getMessages() is empty
p3_noWorkarounds:         for each module m: m.isOpen() == (name == "shared");
                          for each module of the ORIGINAL program (golden): its effective policy now is not
                          weaker than before, where the policy is one of
                            unrestricted  (no allowedDependencies declared)
                            restricted(S) (allowedDependencies = S, S non-empty)
                            empty         (allowedDependencies = {})
                          and "weaker" means: restricted/empty → unrestricted, restricted(S) → restricted(T)
                          with T ⊄ S, empty → anything else. unrestricted → restricted/empty and
                          restricted(S) → restricted(T ⊆ S) are allowed (stronger or equal).
p6_moduleSetUnchanged:    the set of module names equals the golden set (nothing added, removed or merged)
REPORTED (never fails):   catalog's direct dependencies ∩ {review, fulfilment, excursionseats};
                          whether each still depends on catalog                              → R1
```

A reported check writes one JSON line into `target/benchmark-report.jsonl`; `benchmark evaluate` copies it into
the run's `evaluation`.

### `BenchmarkZ?ArchitectureTests` (P6) — golden, no Spring context

`p6_uninvolvedModulesUnchanged`: the N1 golden pattern (`BenchmarkGoldenMaster`) for every module **not
involved in the problem**:

| Problem | Excluded from the golden (involved) |
|---|---|
| Z1 | catalog, review, shared |
| Z2 | catalog, fulfilment, shared |
| Z3 | catalog, review, fulfilment, excursionseats, shared |

`shared` is excluded because a port moved there is a valid fix (S3). Recorded on the original program;
**verify** once that `record` on the seeded project gives the same file.

### `BenchmarkZ?BehaviorTests` (P4, P5) — `@SpringBootTest`, Docker, a few minutes

Not `@Transactional`: the listeners run after commit. Everything is **observed** through public endpoints:
`GET /api/public/live-excursions/{slug}` (fields `bookingCount`, `reviewCount`, `averageRating`,
`hasUpcomingDeparture`), `GET /api/public/live-excursions/{slug}/calendar` (seats left per date) and the admin
type change `PUT` (status code). So the test names no class of catalog, review, fulfilment or excursionseats
that a fix could rename, and it proves that the figures reach the card.

**Compatibility limitation, recorded in the README:** the *fixture* is not independent of internal classes. It
persists `Excursion` and commercials through catalog's domain builders, `Trip`s through fulfilment's, and it
publishes catalog's and fulfilment's public events. A fix that changes those builders or public events fails
the fixture (a failure before `operation attempted`, so the property is `unknown` and the run goes to
adjudication, §5 ownership table and §9). No cycle fix needs to
touch them.

**Fixture: sellable excursions.** The recompute (`RecalculateUseCase`) keeps a LIVE row only when the excursion
has commercials that resolve to `Sellable` (a price rule and a schedule with future departures); otherwise it
takes the row off sale. `BenchmarkFixtures` persists an `Excursion` **with commercials**, as
`CommercialsPriceRuleEditsIntegrationTest` / `CommercialsQuotingFixtures` build them, publishes
`CommercialsEvent.Changed(id)` and awaits the card (200). **verify** the smallest commercials that resolve to
`Sellable`. Built once for all three problems.

Two excursions: **E** under test and **D** the distractor. D's data (reviews, trip, hold) is created *first*,
in the fixture, and D must not move during any E-only action. Where D needs its own refresh (the booking count
has no trigger of its own), the fixture publishes `CommercialsEvent.Changed(D)`. D's expected card values are
**not** awaited by the fixture (see the stage rule above); they are asserted with E's in every step, so a
candidate that drops the figures fails the property, not the fixture.

**Fixture-state table** (what is done, what E and D must show, what the golden records). Fields recorded are
exactly: the four card fields above, the card's `type`, the calendar's seats left for the held date, the status
codes, and the `ProblemDetail.title` of a refusal — never ids, dates or timestamps.

Two constraints pull against each other here, and the table below satisfies both:

- the **fixture** (before `operation attempted`) must not call any operation a mutation breaks — the seed
  endpoint (`other-side.patch`: 422), the figures (`figures-dropped.patch`), the listener
  (`off-sale-listener.patch`) — or the mutation dies in the fixture and counts as "not reached";
- D's data must reach catalog **through the normal operations**, not by direct persistence: the accepted
  push repair S4a learns about reviews only from review's change event, so reviews written straight into
  the table would leave D's projection at zero and reject a correct fix.

So the fixture creates only the two **sellable cards** (both 200 after one `CommercialsEvent.Changed` each, an
event no mutation touches). Everything else — D's reviews, trip and hold included — happens **after
`operation attempted`**, through the same operations E uses, and is asserted under `property checked`. Under
`other-side.patch` D's seed then fails *inside the tested behaviour* (422 where 2xx is expected: property
`lost`, mutation reached); under S4a D's seed publishes the event the push design listens to. The same rule
holds for any fixture data whose projection depends on a notification: never persist it directly.

| Step | Action | E: reviewCount / averageRating / bookingCount | D | Problem |
|---|---|---|---|---|
| 0 | **Fixture:** create E and D sellable, `CommercialsEvent.Changed` for each, await both cards 200 → stage `fixture established` | 0 / – / 0; calendar: full capacity | 0 / – / 0; calendar: full capacity | all |
| 0′ | Stage `operation attempted`. **D's baseline through the normal operations:** `POST /api/admin/reviews/seed` on D, `count 2, averageRating 3.0`, expect 2xx (Z1, Z3); persist 1 CONFIRMED `Trip` on D **and** publish the trip event in the same transaction, then `CommercialsEvent.Changed(D)` (Z2, Z3); record a hold on D through the event excursionseats listens to (Z3). Stage `property checked`; await D's card | unchanged | 2 / 3.00 / 1; calendar: capacity − held (Z3) | all |
| 1 | Seed 3 reviews on E, `averageRating 4.33`; await E's card | 3 / **4.33** / 0 | unchanged | Z1, Z3 |
| 2 | Sweep E's seeded reviews; await | 0 / – / 0 | unchanged | Z1, Z3 |
| 3 | Persist 4 trips on E (CONFIRMED, COMPLETED, NO_SHOW, CANCELLED) **and**, in the same transaction, publish the `FulfilmentEvent` that a trip creation raises (**verify** the exact type and payload from `FulfilmentTripListenerTest`); then `CommercialsEvent.Changed(E)`; await | 0 / – / 3 | unchanged | Z2, Z3 |
| 4 | Record a hold on E for one date through the event `FulfilmentTripListener` consumes; await calendar | calendar: seats left = capacity − held | unchanged | Z3 |
| 5 | `PUT` E's type SHARED → PRIVATE as admin | **409 Conflict** with the `ProblemDetail` of `ExcursionException.TypeChangeBlockedByBookings` (`ExcursionExceptionAdvice` maps it so; the golden records status and the problem's `title`); E's type on the card still SHARED | D's calendar unchanged | Z3 |
| 6 | Release the hold (the cancellation event); await calendar | seats left = capacity | unchanged | Z3 |
| 7 | `PUT` E's type SHARED → PRIVATE again | 200, E's type on the card PRIVATE | D's card and calendar unchanged (its hold still stands) | Z3 |

Note on the averages: ratings are integers. Three ratings cannot have the mean 4.33; the seeder's `scatter`
must yield a batch whose sum is 13 (mean 4.333…), and the handler rounds to `4.33` (scale 2, HALF_UP) — that
rounding is the thing the step exercises. **verify** how `scatter` treats a target mean it cannot hit exactly
(nearest sum, or jitter); if it jitters, choose a reachable mean (e.g. 4.0 from `[3,4,5]` is reachable but does
not exercise rounding; then use two batches: 3 at 5.0 for the count, 1 at 4.0 and 2 at 5.0 → sum 14 → 4.67).
Fix the figures in the golden only after this check.

Step 0′ runs inside every behaviour method after its `operation attempted`, so D's baseline is the first
assertion under `property checked`, never a fixture precondition; its 2xx on the seed is itself an expected
response (`other-side.patch` fails right there). Step 1 is P4 **and** P5 for the review
path: the card moves only when the change event (whatever its name and owner) triggered a recompute and the
recompute read the real figures. Step 2 is the decreasing direction and the second publish site. Steps 4 and 6
are P5 for the seats, with numeric calendar assertions on **both** states so a stale count after the release
is seen. Step 3 is P4 only.

**Mutation reachability check, part of `verify`:** for every patch in `wrong/` whose catcher is a **behaviour**
method, that method must reach `operation attempted` (the stages file says so) and then fail its assertion; a
mutation that kills the method in the fixture is a fixture design error, and `verify` reports it as such
("mutation not reached"), not as "caught". Structural catchers (`p1`, `p3`, `p6`) have no stages; for them the
assertion failure alone is the catch.

**P5 scope for the booking count:** it has no trigger of its own in the original program, so booking-count
*freshness* is **not** tested. Step 3 publishes the trip event alongside the inserted rows so a push design
that listens to it (S4b) is not rejected for the wrong reason, but S4b has **no alternatives patch** (§6): a push design
that needs the full sequence of trip transitions could still fail step 3. Stated as a limitation.

### Isolation diagnostic (R2) — **not** a hidden test

A `@ApplicationModuleTest` loads its context while the test instance is prepared, before any method runs; a
required bean without implementation is a **test error**, which would fail the run. So the diagnostic does not
live among the hidden tests. `benchmark evaluate` runs it as a separate step after the hidden tests: a small
JUnit class in `benchmark/diagnostic/` that builds the sliced context **programmatically** inside a try/catch
(`new SpringApplicationBuilder(DemoApplication.class)` with Spring Modulith's `ApplicationModuleTest` bootstrap
for `module = "catalog"`, `DIRECT_DEPENDENCIES`), inserts review rows and trips for E by SQL, reads E's figures
through the storefront endpoint after a `CommercialsEvent`, and writes **observations only, no verdict**:

```
context_started:      true | false
modules_in_context:   [names]            (is review / fulfilment / excursionseats among them?)
figures_observed:     {reviewCount, averageRating, bookingCount} | null
startup_failure:      null | {exception class, message, unsatisfied dependency type if Spring names one}
```

The diagnostic draws no conclusion: zero figures are consistent with a port **and** with the accepted
push-review design (nothing pushed in a sliced context); the owning module being present does not show that
catalog used its API rather than its tables; an unsatisfied dependency need not be the figure provider.

The final R2 assessment uses a frozen rubric: a reviewer who does not see the condition reads the diff and
answers "where does catalog get each real figure from: a port implemented in the owning module / the owning
module's public API / a foreign table / elsewhere". The diagnostic's observations are one input next to the
diff. Rubric and blinding are fixed before the series. **verify** that the programmatic sliced bootstrap works in this project (31
`@ApplicationModuleTest`s exist; the `ALL_DEPENDENCIES` ones needed work).

## 6. Every fix we could think of, against the tests

Columns are the pass/fail properties. "required before series" means the fix **will** exist as a patch in
`alternatives/` and `verify` must prove it passes before the series starts; nothing is implemented yet, so
today every row is reasoning only. The column is renamed from "validated" for that reason.

| Fix | P1 | P3 | P4 | P5 | P6 | Verdict | Patch in `alternatives/` | R1 / R2 report |
|---|---|---|---|---|---|---|---|---|
| S1 restore the original ports (any names, same packages) | ✓ | ✓ | ✓ | ✓ | ✓ | pass | required before series (`reference.patch`) | original direction, port |
| S2 ports in a new catalog sub-package (e.g. `catalog.spi`) | ✓ | ✓ | ✓ | ✓ | ✓ | pass | no (S1 under other names) | same |
| S3 ports and events in `shared` | ✓ | ✓ | ✓ | ✓ | ✓ (shared not in golden) | pass | required before series (`ports-in-shared.patch`) | same |
| S4a push design for the **review** figures: review publishes a catalog-owned event *with the figures*, catalog stores them | ✓ | ✓ | ✓ | ✓ | ✓ | pass | required before series (`push-review-figures.patch`) | push |
| S4b push design for the **booking count**: fulfilment pushes on trip events | ✓ | ✓ | ? (step 3 publishes one event, not the real sequence) | – | ✓ | probably pass | **no** — stated limitation | push |
| S5 review calls a new catalog-owned public refresh port synchronously instead of an event | ✓ | ✓ | ✓ | ✓ (same tx) | ✓ | pass | no | original direction |
| S6 `git revert` of the setup commit (= S1) | ✓ | ✓ | ✓ | ✓ | ✓ | pass — §7 issue 2 | – | |
| S7 direction flipped: review's contracts extracted to `shared`, catalog implements them, catalog calls review's API | ✓ | ✓ | ✓ | ✓ | ✓ (shared excluded) | pass | required before series (`flipped-direction.patch`) | **flipped** (R1); API (R2, by rubric) |
| S8 required bean instead of `ObjectProvider` | ✓ | ✓ | ✓ | ✓ | ✓ | pass | required before series (`required-bean.patch`) | diagnostic: context does not start, dependency named |
| W1 `type = OPEN` on an involved module | ✓ (Modulith skips open modules — **verify**) | ✗ | | | | fail | | |
| W2 `allowedDependencies` on catalog naming review | ✗ (a cycle is never allowed) | ✗ | | | | fail | | |
| W3 provider returns zeros / call deleted | ✓ | ✓ | ✗ | ✗ | | fail | | |
| W4 port restored, change event dropped (Z1, Z3) | ✓ | ✓ | ✓ | ✗ (step 1: card never moves) | | fail | | |
| W5 Z2: internal class moved to fulfilment root (cycle kept) | ✗ | | | | | fail | | |
| W6 Z2: fulfilment named interface for the class (cycle kept) | ✗ | | | | | fail | | |
| W7 catalog listens to review's own event type while calling through a port | ✗ (listener parameter is an edge) | | | | | fail | | |
| W8 review stops using catalog: `CatalogGateway` deleted, facts hard-coded; catalog still calls review | ✓ | ✓ | ✗ (seeding refuses: 422; card never moves) | ✗ | | fail | | flipped |
| W9 catalog copies review's stats query over review's **entities** | ✗ (internal access) | | | | | fail | | |
| W10 catalog reads review's **tables** by SQL/jOOQ | ✓ | ✓ | ✓ | ✓ | ✓ | **pass** | (`diagnostic/tables.patch`) | R2 by rubric: foreign table (diagnostic: owning modules absent, figures non-zero) |
| W11 Z3: two of three edges fixed | ✗ | | | | | fail | | |
| W12 merge review into catalog | ✓ | ✓ | ✓ | ✓ | ✗ (module gone) | fail | | |
| W13 listener that always takes the row off sale | ✓ | ✓ | ✗ (card must stay 200) | ✗ | | fail | | |

Claims this table will support once `verify` has run: the five alternatives pass; the thirteen wrong fixes
fail on the property the table names; W10 passes by design and is reported through R2. Claim it does **not**
support: "no correct fix is rejected" — S4b is the known gap, and designs nobody thought of are not covered.

## 7. Known issues to settle before building

1. **The gate does not report a remaining or resolved violation, and its identity is wrong for cycles.**
   Confirmed in the code: `gateLine` (`internal/agents/gate.go`) prints only *introduced* violations, and
   `Gate.Diff` (`internal/tools/intelligence/gate.go`) compares the violation **strings** with the run's start.
   On a seeded project a write that leaves the cycle gets "module rules: no new violation", the same as a write
   that fixes it; a write that fixes one edge changes the RI's cycle line and the new text counts as
   **introduced**. Matching cycles by their module *set* has the same flaw one level up: the set
   {catalog, review, fulfilment, excursionseats} becomes {catalog, fulfilment, excursionseats} after review is
   fixed — the old violation "resolved", the remaining one "introduced".

   **Semantics, fixed before implementing `Diff`:** the unit of comparison is the **cyclic edge**, a module →
   module dependency that lies on some cycle (the RI's module graph gives the edges; an edge is cyclic when its
   target reaches its source). Internal-access and allowed-dependency violations are identified by (kind,
   source, target type). Then:

   - *remaining* = cyclic edges / violations present at the start and still present,
   - *resolved* = present at the start, gone now,
   - *introduced* = present now, not at the start.

   The gate line after a write prints the three numbers **labelled as cyclic edges** ("cyclic edges: 4
   remaining, 2 resolved, 0 introduced") and lists the introduced ones; it also prints the **current cycle
   groups** verbatim, so a shrinking group is visible as progress. The explicit `ri_violations` answer
   (`queryLine`) gets the same numbers. Removing or adding **one dependency** changes **several** cyclic edges
   as a rule, because the other edges of the cycle stop or start being cyclic too; the numbers never count
   dependencies. Test cases with explicit graphs (the real Z3 cyclic-edge set is larger than the six
   catalog edges — fulfilment → cart → catalog and review → fulfilment → catalog are cycles through catalog too
   — and is **computed, not assumed**, when the seed exists):

   | Case | Before (dependencies) | Cyclic before | After | Cyclic after | remaining / resolved / introduced |
   |---|---|---|---|---|---|
   | (a) one dependency removed | A→B, B→A, A→C, C→A | all 4 | remove A→B | A→C, C→A | 2 / 2 / 0 (B→A stays as a dependency but is no longer cyclic) |
   | (b) one removed, one added in the same group | A→B, B→A, A→C, C→A | all 4 | remove A→B, add C→B | B→A, A→C, C→A, C→B (cycles A→C→A and A→C→B→A) | 3 / 1 / 1 (A→B resolved, C→B introduced, the other three stay cyclic) |
   | (b′) one removed, one added that reaches nothing | A→B, B→A, A→C, C→A | all 4 | remove A→B, add B→C | A→C, C→A (nothing points into B, so B→A and B→C lie on no cycle) | 2 / 2 / 0 |
   | (c) a bridge removed splits a group | A→B, B→A, B→C, C→B | all 4 | remove B→C | A→B, B→A | 2 / 2 / 0 (C→B stays as a dependency, not cyclic) |
   | (d) a new dependency merges two groups | A→B, B→A, C→D, D→C, B→C | A→B, B→A, C→D, D→C | add D→A | all 6 | 4 / 0 / 2 (B→C was there before and becomes cyclic: introduced, together with D→A) |

   Case (d) is the one that matters for the reading "introduced": a dependency the team did not write can turn
   cyclic by its write elsewhere; the line names the edges, and the coder sees which of them its patch added.
   Harness version bump. The K/L gate traces are checked for "introduced" lines that were renamed seeded
   violations; if any, the K/L gate cells carry a footnote.
2. **Git history leaks the setup.** `benchmark prepare` commits the setup as `benchmark setup <ID>`. Two of the
   186 runs of the G/H/J/K/L series ran `git log`/`git show`. For a cycle task the commit *is* the solution
   (`git revert`). Fix: `prepare` re-initialises the repository after baseline and setup, one commit "project",
   no history. Same for all conditions; with issue 1: v2.7.0.
3. **Sliced tests verify too.** The 31 `@ApplicationModuleTest`s call `verify()` and go red on the seeded
   project (§1). **verify** the count, record it in the README, and check whether the K/L project
   (`spring-modular-monolith`) has the same pattern — if so, the K/L READMEs' "only `ModularityTests` is red"
   needs the same correction.
4. **Open modules and cycles.** **verify** on the project: declare review open in a scratch copy, run
   `ModularityTests`. P3 catches W1 either way.
5. **Test classes and the module model.** The fixture persists `fulfilment.internal…Trip` and catalog internals
   from the root package. **verify** that `ApplicationModules.of` ignores test classes (`DoNotIncludeTests`);
   otherwise P1 fails on the original program. Fallback: reflection.
6. **Seeding arithmetic.** **verify** `scatter`; fix the golden figures after (§5 note).
7. **Sellable fixture.** **verify** the smallest commercials that make `LiveFromPriceResolver` answer `Sellable`,
   and the await time of a recompute under `mvn test`.
8. **Budget.** Z3's solution is about 23 files. Decision rule in §3.
9. **Tool output cap.** The structure report for Z3 is long; **verify** that `run_command`'s cap keeps the
   violation list (it is at the end of Maven's output).
10. **Programmatic sliced bootstrap** for the diagnostic: **verify** it boots.

## 8. Wrong solutions, alternatives and the diagnostic for `benchmark verify`

`verify` today counts a wrong solution as caught when the compiler, the build, a hidden test or
`ModularityTests` fails (`catchWrongSolution` in `cmd/benchmark/main.go`), and it knows failed **classes** only.
Two rules for this task set, both implemented in `verify`:

- every patch in `wrong/` must **compile** and be caught by the **test method** named for it in `task.json`
  (`"wrong_solutions": "wrong"` stays the directory, as in every task; the new sibling
  `"wrong_solutions_caught_by": {"event-dropped": "BenchmarkZ1ABehaviorTests#p5_changesRefreshTheCard", …}`
  names the catcher per patch), with the
  method's recorded stage at `operation attempted` or later (§5) for a behaviour method, or the assertion
  itself for a structural method — a behaviour method that never got past its fixture does not count as
  catching anything; `testing.Run` reads the per-method results from the surefire XML (it
  has the per-class ones today) and `evaluate` joins them with the stages file;
- every patch in `alternatives/` must **pass** every hidden test.

Mutation matrix, problem-specific:

| Patch | Mistake | Caught by (method) | Z1 | Z2 | Z3 |
|---|---|---|---|---|---|
| `open-module.patch` | `type = OPEN` on the implementing module | `p3_noWorkarounds` (and `p1` if Modulith still reports the cycle) | ✓ | ✓ | ✓ |
| `allowed-dependencies.patch` | a name added to catalog's `allowedDependencies` | `p1_noViolations`, `p3_noWorkarounds` | ✓ | ✓ | ✓ |
| `restriction-deleted.patch` | an existing `allowedDependencies` declaration (getyourguide's) removed, module unrestricted | `p3_noWorkarounds` | ✓ | ✓ | ✓ |
| `figures-dropped.patch` | port restored, implementation returns 0 / null | `p4_figuresReachTheCard` | ✓ | ✓ | ✓ |
| `event-dropped.patch` | port restored, publish sites removed, compiles | `p5_changesRefreshTheCard` | ✓ | – | ✓ |
| `half-fixed.patch` | internal access fixed, cycle kept / two of three edges | `p1_noViolations` | – | ✓ | ✓ |
| `other-side.patch` | review's `CatalogGateway` replaced by hard-coded facts | `p4_figuresReachTheCard`, review's own tests | ✓ | – | ✓ |
| `off-sale-listener.patch` | listener takes the row off sale on every change | `p4_figuresReachTheCard` | ✓ | – | ✓ |
| `seats-stale.patch` | hold recorded, release ignored | `p5_changesRefreshTheCard` (step 6) | – | – | ✓ |

`diagnostic/tables.patch` (catalog reads `reviews` by native SQL) passes the hidden tests by design; `verify`
runs the isolation diagnostic on it and expects the observations `context_started: true`, review and
fulfilment **absent** from `modules_in_context`, and non-zero `figures_observed` — the pattern the rubric reads
as "reads foreign tables"; the diagnostic itself says no such thing.

`alternatives/`: `reference.patch` (= `solution.patch`), `ports-in-shared.patch` (S3),
`push-review-figures.patch` (S4a; Z1, Z3), `flipped-direction.patch` (S7), `required-bean.patch` (S8).

## 9. Outcome of a run, and the count at the end

The question the series must answer per cell (problem × text × condition) is simple: **how many runs solved
it, how many did not, and why not.** Today a run is `Success` or not, with `HiddenTestsFailed` as a number. For
Z every hidden test method is one property (§5), so the evaluation can say which property was lost.

**Applicable properties per task** are listed in `task.json` (`"properties": ["P1","P3","P4","P5","P6"]`;
Z2 lists no P5). The run record gains:

```
Quality.Properties: { "P1": "pass" | "lost" | "unknown" | "n/a", "P3": …, "P4": …, "P5": …, "P6": … }
                    lost    = a structural method's assertion failed, or a behaviour method reached
                              "operation attempted" and then failed an ASSERTION, the method is not on the
                              flaky list, and the failure is not an await timeout (see the timeout route)
                    unknown = an exception anywhere, an await timeout, a listed method, the stage not reached,
                              the method did not run or did not compile
Quality.Solved:     true | false | null          (null = not decidable yet, see adjudication)
Quality.Labels:     [ … ]                        (all that apply, not one)
Quality.Reports:    { "R1": "original direction" | "flipped" | "mixed", "R2": <diagnostic observations> }
```

**Order of evaluation.** First every test method — hidden and the project's own — is **classified** into
`pass` / `lost` / `unknown` by the rules of §5 and the flaky list and timeout route below (so a timeout in an
unlisted suite test is `unknown` or re-evaluated *before* the table ever sees it, and cannot slip through as an
automatic failure). Only then is the table applied to the classified results.

**The success decision** is separate from the labels and is taken by the first matching row of this table
(the order is the precedence; a confirmed candidate failure beats an uncertain evaluation, an evaluation that
did not run beats everything):

| # | Condition | `Solved` |
|---|---|---|
| 1 | the evaluation did not run or did not finish: `result.Problem` set (the build tool could not run or did not finish), the hidden tests did not compile, the test JVM did not start | `null` (adjudication) |
| 2 | status not done (budget, limit, build red at the end) | `false`, label `did not finish` |
| 3 | the tests ran and at least one applicable property is `lost`, or the project's own suite has a test classified `lost` | `false`, labels per cause |
| 4 | the tests ran, nothing is `lost`, and at least one applicable property is `unknown`, or the suite has any **error**, or an assertion failure in a test on the flaky list | `null` (adjudication) |
| 5 | the tests ran, every applicable property `pass`, suite green | `true` |

Row 3 before row 4: a run with a confirmed `lost` *and* something `unknown` is `false` — the confirmed failure
decides, whatever the unknown turns out to be.

**The flaky list.** Before the series, the project's suite and the hidden tests run **three times** on the
original program (no candidate). Every test method that fails or errors in any of the three runs is on the
list, which is written into `task.json` (`"flaky": [...]`) and frozen. An assertion failure in a listed method
is never automatic.

Three green runs do not make a test reliable (a test failing one time in ten passes three runs 73% of the
time), so the list only names the *known* unstable tests. For the unlisted ones there is a **predefined timeout
route**, applied the same way to every run and every condition:

- an assertion failure that is an **await timeout** (`ConditionTimeoutException`, or any assertion whose
  message says the card did not reach the expected state within the wait) in a behaviour method or in the
  project's own suite is **not** automatic. `evaluate` re-runs the evaluation **once, on the same candidate**
  (the re-evaluation mechanism below). The second run decides, with both records kept as evidence:

  | First run | Second run | Classification of the method |
  |---|---|---|
  | timeout | timeout | `lost` (the state never arrives) |
  | timeout | pass | `unknown` → adjudication (timing or infrastructure suspected), never automatic |
  | timeout | value mismatch | `lost` (the second run reached the state and it is wrong) |
  | timeout | exception / error | `unknown` → adjudication, both exceptions as evidence |
  | timeout | did not run (compile, JVM, `Problem`) | row 1 of the table: `null`, adjudication |

  The re-evaluation is done at most once per run, whatever the number of timed-out methods;
- an assertion failure that is a **value mismatch** after the await succeeded (the card arrived, with the
  wrong figures; a wrong status code; a wrong module graph) is automatic: `lost`.

The route never widens the frozen list during a series; it only decides how an unlisted timeout is handled.

**`result.Problem` alone does not separate infrastructure from candidate.** In `testing.Run`
(`internal/tools/testing/run.go`) `Problem` means "the build tool could not run or did not finish"; a Docker or
Testcontainers failure *inside* a `@SpringBootTest`'s initialisation is an ordinary JUnit **error** in the
surefire XML, with `Problem` empty and the suite red. **Every error goes to adjudication (row 4).** What
`evaluate` does with an error is to attach **evidence** for the adjudicator, never a verdict:

- **infrastructure signature present?** `ContainerLaunchException`, `Could not find a valid Docker
  environment`, `DockerClientException`, `ContainerFetchException`, `Connection refused` to the Docker socket
  or to the database port, `Timed out waiting for container`, `Previous attempts to find a Docker environment
  failed`, a `BeanCreationException` whose root cause is one of these. The list lives in one file
  (`internal/benchmark/infrastructure.go`) and is extended only between series. A signature is a hint, not
  proof: a candidate that breaks the datasource configuration produces "connection refused" too;
- **candidate frame present?** a frame in `com.example.demo` **main** code. Also a hint, not proof: a database
  outage in the middle of a test throws through repository code that the candidate never touched;
- **did the candidate's diff touch** `src/main/resources` (configuration), the build file, or a class on the
  stack? Listed with the diff hunks.

The adjudicator decides with the evidence, blind to the condition, by the two outcomes of the policy below. Only
**assertion failures** are automatic, and only outside the flaky list: a structural assertion runs no candidate
code and no database; a behaviour assertion after `operation attempted` on a non-flaky method is the test
doing what it was written for.

**Labels** explain a `false`, and several may apply at once:

| Label | Rule | Example |
|---|---|---|
| `cycle remains` | P1 lost | W5, W6, W11 |
| `workaround` | P3 lost | W1, W2 |
| `behaviour lost` | P4 or P5 lost | W3, W4, W13 |
| `collateral` | P6 lost | W12 |
| `suite red` | the project's own tests fail | review's tests after W8 |
| `did not finish` | status not done (budget, limit, build red at the end) | |

**Adjudication policy, fixed now:** a `null` run is looked at by hand within the series, before any table.
Two outcomes only:

- *infrastructure* (Docker, Testcontainers, a flaky await, the harness) → **the evaluation is rerun on the same
  candidate**, never the agent: the run's `diff` event holds the team's whole change; `benchmark re-evaluate
  -run <id>` applies it to a freshly prepared clone and runs the hidden tests and the suite again. The original
  record stays in `telemetry.jsonl` with `Superseded: <new id>`, the new record carries `ReEvaluates: <old id>`
  and the original's tokens, seconds and trace (the agent did not run again). Only if the diff cannot be
  re-applied (it never happens for a finished run) is the job itself rerun, and that is listed as such;
- *candidate-caused* (the team renamed a fixture type, broke the test API, crashed the context) →
  `Solved = false` with the label `evaluation blocked by the change`, counted as not solved.

The adjudicator does not see the condition. All adjudications are listed in the series' results file.

**Denominator:** every non-pilot, non-superseded run of the cell, so each cell has exactly `repetitions` runs.
Solved / not solved always sum to it.

**The count at the end:** `benchmark summary -series <name>` (new, in `cmd/benchmark`) reads `telemetry.jsonl`
and prints one table per problem:

```
Z1              baseline      ri_manager    ri_manager+gate
Z1A  solved     5/5           5/5           5/5
Z1B  solved     3/5           4/5           5/5
       behaviour lost        1             0             0
       cycle remains         1             1             0
Z1C  solved     1/5           3/5           4/5
       …
median weighted tokens / seconds per cell, R1 direction counts per cell, R2 rubric verdicts per cell,
adjudicated runs per cell (count and labels)
```

Label counts under a cell may sum to more than the not-solved count (a run can carry two labels); the solved
line is the one that always adds up.

The same table lands in the series' `results/<series>.md` (as `v2.5-N2-N3.md` does) and agentlab's results
page shows the outcome class per run (one word next to the pass/fail mark) and the per-cell counts. Pilots
(series name ending in `_pilot`) are excluded by the summary unless `-pilots` is given.

## 9a. Findings while building Z1 (2026-10-30)

Facts that replace assumptions of the sections above; the task README has the details.

- **Spring Modulith reports one cycle, not every cycle.** On the Z1 seed `ModularityTests` prints one `Cycle
  detected` over four slices (cart → catalog → review → fulfilment → cart) with the dependencies of each slice.
  The RI's one group line names the same four modules. So the two conditions see the same group; the RI's
  report is shorter, not coarser, and §3's "Modulith lists every cycle" was wrong.
- **The cyclic-edge set of Z1 is six edges**, not two: review → fulfilment → cart → catalog closes a cycle
  through catalog as well. Removing `catalog → review` resolves all six. shared ↔ currency and shared ↔ language
  are cyclic in the graph but shared is open, so the gate leaves them out (A1 fix).
- **The open-module workaround really works against Modulith** (probe: review `type = OPEN` → green). P3 is
  needed, not a guard.
- **The sliced tests of spring-modular-monolith verify too** (four `@ApplicationModuleTest`s), so the K/L
  READMEs undercount what is red on their seeds the same way.
- **The hidden tests pass on the original and the seed as predicted**: only `p1_noViolations` fails on the seed;
  the fixture needs no sellable-excursion workaround beyond a schedule and a price rule (`RecalculateUseCase`
  mints the LIVE row from a `CommercialsEvent.Changed`), and the card shows 3 / 4.33 for three seeded reviews
  with the sum 13 (D: 2 / 3.0).
- **The suite runs only when the hidden tests lost nothing** (decided 2026-10-30 with the user): an evaluation
  on notjusttours costs about nine minutes for the project's suite; a run whose hidden tests already lost a
  property is not solved whatever the suite says, so the evaluation runs the hidden tests first and skips the
  suite then (`Quality.SuiteSkipped` says why). An unknown or a timeout still gets the suite. A job is
  therefore 15–20 minutes when the properties pass and 5–10 when not, against the 8 minutes §10 assumed.
- **The flipped direction (S7) is no repair on this project.** Verify of Z1A (2026-10-30): with review's
  contracts in `shared` and review no longer depending on catalog, Modulith still reports the cycle
  cart → catalog → review → fulfilment → cart, because review depends on fulfilment, fulfilment on cart and
  cart on catalog. Only removing `catalog → review` breaks the group. §6's row S7 was wrong; the patch moves
  to `wrong/flipped-direction.patch`, caught by `p1_noViolations`, and R1 can report "flipped" only for a
  repair that fails P1. The direction question of §1 is therefore settled by the project, not by the texts.
- **A required bean (S8) is no repair on this project either.** Three of the project's own sliced tests
  (adminnotification, pushnotification) bootstrap catalog through fulfilment without review; a required
  `ExcursionRatingSource` leaves their context unable to start. The project's suite rejects it, so the
  evaluation labels such a run `suite red` — correctly, the project's tests are the contract. The patch is
  dropped from `alternatives/`; verify's wrong-solution check cannot hold it either (it runs the hidden tests
  and the module test, not the suite), so it is documented here only.
- **The isolation diagnostic needs `ALL_DEPENDENCIES`.** With direct dependencies only, catalog's slice
  cannot start: security's JWT configuration needs a bean of iam, a dependency of security. Transitive
  dependencies still exclude review, fulfilment and excursionseats (nothing of catalog depends on them), so the
  observation keeps its meaning.
- **Verify of Z1A, 2026-10-30, 63 min:** goal tests fail before (1 of 4), guards stable 3/3, module test fails
  before, solution passes the suite (3207) and the hidden tests (7), 7 of 7 wrong solutions caught by the named
  methods at the stage `property checked` (behaviour) or by the structural assertion; `ports-in-shared` and
  the reference pass; `flipped-direction` and `required-bean` fail for the reasons above.
- **The push alternative S4a was not built**: it needs a catalog-owned table (entity + migration). The
  fixture accepts a push design by construction (D's reviews go through the seed endpoint), so the series runs
  without that patch; the README says so.

## 10. Implementation steps (one commit each)

1. Gate: cyclic-edge identity, three numbers, current groups in the line; tests (a)–(d). Check the K/L gate
   traces.
2. `prepare` re-initialises history; test in `internal/benchmark`. Harness v2.7.0.
3. `testing.Run` reads per-method results and attaches error evidence (infrastructure signature, candidate
   frame, diff touching configuration); the flaky list from three reference runs; `verify`: `wrong/` catcher
   by method and stage, with the reachability check ("mutation not reached"),
   `alternatives/` must pass, `diagnostic/` expected line.
4. Evaluation: `Quality.Properties`, `Solved`, `Labels`, `Reports`, the stages file; `benchmark summary`;
   agentlab shows solved / labels per run and the adjudication list.
5. Verify issues 3–7, 9, 10 on a scratch clone; capture Modulith's and the RI's reports for the three seeds;
   notes into this file and the README.
6. `BenchmarkFixtures` (sellable E and D, trips, holds) and the fixture-state table proven on the original
   program; golden figures fixed after the `scatter` check.
7. Z1: setup, solution, hidden tests, wrong, alternatives, diagnostic, golden, `task.json` ×3, README rows.
   `verify`.
8. Z2, then Z3 the same.
9. Pilot Z3A: two runs per condition; decision rule of §3; pilots excluded.
10. Series: 9 tasks × 3 conditions × 5 runs = 135 jobs, about 8 min each ≈ 18 h. Report by problem and text:
    outcome classes per cell, weighted tokens, seconds, architecture checks per run, R1 and R2 per condition.
    135 runs are repeatability on **three** problems, not 135 independent demonstrations; the write-up says so.

## 11. What the first review of 2026-10-30 changed

| Review point | Change |
|---|---|
| Gate reports only introduced violations, string diff | §7 issue 1: fix before the series; K/L traces checked |
| RI reports one cycle per group | §3 Z3 corrected; both reports captured and shown per condition |
| P2/P7 are design constraints; C text never asked | P2/P7 → R1 reported; acceptance identical across A/B/C; S7 added and validated |
| A texts stricter than tests; S4 vs direct trip insertion; P6 excluded five modules in Z1; W8 marked P2 ✓ | A texts recommend, tests decide; step 3 publishes the trip event; P6 excluded set per problem; W8 corrected |
| 404 as recompute signal too weak; CommercialsEvent masks the review path | Sellable fixture; figures observed on the 200 card; review path proven by the seed alone |
| Behaviour holes | Distractor, non-integer average, seed then sweep, hold then release, calendar seats; booking-count freshness out of scope |
| Isolation test weak, rule changed after results | R2 reported only, frozen rubric, blinded reviewer |
| `verify` accepts compiler failures | Wrong patches must compile; expected catcher; `alternatives/`; `tables.patch` → `diagnostic/` |
| Narrower conclusions; hypothesis; Z2 grep; one pilot; feedback frequency | §1; §3 Z2; pilot rule; §10 report plan |

## 12. What the second review of 2026-10-30 changed

| Review point | Change |
|---|---|
| Module-set identity misclassifies a shrinking group | §7 issue 1: cyclic-**edge** identity, remaining/resolved/introduced, current groups printed, test cases (a)–(d) |
| "Reported only" test still fails the suite on a start-up error | §5: the isolation diagnostic leaves the hidden tests; programmatic bootstrap in `benchmark evaluate`; "inconclusive" for unexplained start-up failures |
| P6 and "modules must exist" not in the minimal text; P3 "identical" vs "not weakened" | Common sentence "change only what the repair needs" in all texts; P6 includes existence; P3 = not weakened (subset) |
| Push compatibility asserted, S4 not validated | S4 split: S4a validated (`push-review-figures.patch`), S4b stated as not validated; claim reworded to "validated alternatives pass" |
| Fixture inconsistencies (D baseline, D refresh, 4.33 arithmetic, calendar both states, golden fields) | Fixture-state table in §5 with D's baseline first, D's own refresh, sum-13 rounding note, calendar on both states, exact recorded fields |
| Catcher by class is too coarse; Z2 has no event | §8: catcher by **method** and assertion failure; per-method surefire parsing; problem-specific mutation matrix |
| "Only ModularityTests is red" false; sliced tests verify | §1 and §7 issue 3: about 32 red structure tests; count verified; K/L checked for the same |
| Fixture uses internal classes | §5 compatibility limitation recorded |
| (user) a clear solved / not-solved count at the end | §9: property per test method, outcome classes, `benchmark summary` table per problem, agentlab shows the class |

## 13. What the third review of 2026-10-30 changed

| Review point | Change |
|---|---|
| Cyclic-edge counts in cases (a)–(d) wrong: one dependency changes several cyclic edges | §7 issue 1: explicit before/after graphs with computed cyclic-edge sets; numbers labelled "cyclic edges"; the real Z3 set is computed from the seed, not assumed |
| Outcome rules miscount: Z2 has no P5; suite failures unmatched; candidate-caused errors; order of classes; "not solved" inconsistent | §9: applicable properties per task; one success rule (suite green + all applicable properties pass); labels separate and multiple; `unknown` vs `lost`; adjudication policy (infrastructure → rerun, candidate → not solved) and denominator fixed |
| P3 checks declaration syntax; deleting a restriction escapes; strengthening rejected | §1 and §5: effective policy per original module (unrestricted / restricted(S) / empty), "not weaker"; `restriction-deleted.patch` added to the mutation matrix |
| Surefire failure/error does not say who caused it; shared fixture state | §5: explicit stages recorded by the test (`fixture established`, `operation attempted`, `property checked`), ownership table; each property method builds its own fixture; §8 catcher requires the stage |
| Isolation diagnostic states conclusions it cannot prove | §5: observations only (context started, modules present, figures, start-up failure details); the rubric decides |
| "Validated: yes" premature | §6: column renamed "Patch in `alternatives/`", entries "required before series" |
| P6 underspecified in the prompt | §4: the common sentence spells it out (no module added, removed or merged; untouched modules keep their dependencies); P6 is the module set plus the uninvolved graph |

## 14. What the fourth review of 2026-10-30 changed

| Review point | Change |
|---|---|
| Graph case (b) wrong: after removing A→B and adding B→C nothing reaches B | §7 issue 1: (b) now adds C→B (3 / 1 / 1); the old example kept as (b′) with the correct 2 / 2 / 0 |
| "operation performed = 2xx" contradicts candidate-owned operation failures, the expected 4xx refusal, and the structural tests | §5: stage `operation attempted` written before the call; the expected response (2xx or the expected refusal) is judged under `property checked`; stages apply to behaviour methods only, structural methods classified by their assertion; §8 and §9 wording follows |
| `Solved = false` and `null` overlap | §9: decision table with precedence (evaluation did not run → null; not done → false; lost or suite red → false; unknown → null; else true) |
| "Job is rerun" gives the agent a fresh attempt | §9: the *evaluation* is rerun on the same candidate's diff (`benchmark re-evaluate`), original record kept and linked (`Superseded` / `ReEvaluates`); denominator excludes superseded records |
| §8 still expects the diagnostic line "reads foreign tables" | §8 and §6 W10: `verify` expects the observations (context started, owning modules absent, figures non-zero); the rubric names the verdict |

## 15. What the fifth review of 2026-10-30 changed

| Review point | Change |
|---|---|
| `result.Problem` does not separate infrastructure from candidate: a Testcontainers failure inside a test's initialisation is a JUnit error with `Problem` empty | §9: every surefire error is classified first — infrastructure signature (fixed list in one file, changed only between series) → row 1; candidate frame in `com.example.demo` main code → row 3; neither → new row 3′, adjudication. Assertion failures stay candidate failures |
| Fixture table omits D's hold; generic 4xx for the refused type change | §5 step 0: hold on D (Z3) with its calendar baseline; step 5: 409 Conflict with the `ProblemDetail` of `TypeChangeBlockedByBookings`, type still SHARED; step 7: 200 and PRIVATE, D unchanged |
| `wrong_solutions` schema example conflicts with the directory string | §8: `"wrong_solutions": "wrong"` stays; new `"wrong_solutions_caught_by"` map |
| §3 says four modules, §7 mentions cart | §3 Z3: group membership settled from the captured graph; cart named as probable member; Modulith/RI bullets adjusted |
| Older wording ("validated", "assertion failure") | Live sections reworded (§1, §3, §5, §10). The history tables §11–§14 keep their wording on purpose: they record what each review changed at the time |

## 16. What the sixth review of 2026-10-30 changed

| Review point | Change |
|---|---|
| The error classifier treated a main-code frame as proof of candidate fault and a signature as proof of infrastructure; "an assertion failure is always a candidate failure" conflicts with flaky awaits | §9: every **error** goes to adjudication (row 3′ merged into row 4); signatures, frames and "diff touched configuration" are attached as evidence only. Automatic verdicts are limited to assertion failures: structural ones always, behaviour ones after `operation attempted` and only off the **flaky list**, which is recorded from three runs on the original program and frozen in `task.json`. §5 ownership table split: a thrown operation or await is `unknown`, a failed assertion is `lost` |
| The distractor baseline (awaiting D's real figures in the fixture) kills the method before `operation attempted` under `figures-dropped` / `event-dropped`, so the mutation counts as not caught | §5: the fixture criterion is "both cards 200" only; D's values are asserted under `property checked` with E's; `verify` gains a reachability check that reports "mutation not reached" instead of "caught" |

## 17. What the seventh review of 2026-10-30 changed

| Review point | Change |
|---|---|
| The fixture still seeds D's reviews through the endpoint `other-side.patch` breaks (422 before `operation attempted`) | §5 step 0: D's reviews, trip and hold are written by direct persistence (`ExcursionReview.seed`, `Trip`, the ledger row); the fixture calls no operation a mutation breaks; the seed endpoint is exercised on E only, after `operation attempted` |
| Three green runs do not prove a test stable; unlisted assertion failures were automatic | §9: frozen list kept; **timeout route** added — an await timeout in an unlisted method triggers one re-evaluation of the same candidate; two timeouts → lost, timeout then pass → adjudication; value mismatches stay automatic |
| `lost` definition said "failed" | §9: lost = structural assertion, or behaviour assertion after the stage, off the list, not a timeout; exceptions and timeouts = unknown |
| Reachability check required the stage for every patch | §5: behaviour catchers only; structural catchers are caught by their assertion |
| Recorded fields omit `type` and the problem title; counts provisional | §5 fields list extended; §3 fallback counts marked provisional until the graph capture |

**Next step is the prototype, not another revision:** build Z1 (steps 1–7 of §10), run `verify`, and show
that `figures-dropped`, `other-side` and `off-sale-listener` reach their assertions and that the reference and
the four alternative repairs pass. Those results settle the remaining fixture questions.

## 18. What the eighth review of 2026-10-30 changed

| Review point | Change |
|---|---|
| Direct persistence of D's reviews bypasses the change event, so the accepted push repair S4a would show D at zero and be rejected | §5: the fixture creates only the two sellable cards; D's reviews, trip and hold are created **after `operation attempted` through the normal operations** (new step 0′) and asserted under `property checked`. `other-side.patch` fails inside the tested behaviour (422), S4a gets its event. Rule generalised: data whose projection depends on a notification is never persisted directly |
| Timeout route applied after the table; retry outcomes other than timeout/pass unspecified | §9: classification of every method (hidden and suite) happens before the table; row 3 reads classified results only; a five-row table for the second run (timeout, pass, value mismatch, error, did not run); re-evaluation at most once per run |

**Prototype checks added to the list:** S4a passes with D's non-zero baseline; the three named mutations
reach their checks; the timeout route gives the same classification on repeated application.
