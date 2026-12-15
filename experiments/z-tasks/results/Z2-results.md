# Z2 results: catalog-fulfilment cycle through an internal type, harness v2.7.0, series `v2.7_Z`

Generated from `D:/agentlab/results/telemetry.jsonl` and the run folders `task-<id>/` (trace, diff, report). Covers all 180 runs of Z2A, Z2B and Z2C: 3 conditions x 20 repetitions per task. Repetitions 1-10 were run alone (2026-11-22 to 2026-11-23), repetitions 11-20 interleaved with Z1 (2026-11-23 to 2026-11-25).

## 1. Setup

| | |
|---|---|
| Harness | multi_agent v2.7.0, commit `7f4ce43`, clean tree, prompt hash `22654c48b228` |
| Model | claude-haiku-5-5 (anthropic), effort medium |
| Project | notjusttours (Spring Boot, Spring Modulith), source clone `d1d08eea`, prepared per run with the seed patch |
| Conditions | baseline (plain tools), ri_manager (manager has the Repository Intelligence tools), ri_manager+gate (plus the architecture gate on every coder patch) |
| Limits | manager 25 calls / 100k tokens, coder 40 / 150k, tester 25 / 100k, run 500k new tokens; cached input not counted |
| Evaluation per run | full project suite (3206 tests, 1 skipped), hidden tests `BenchmarkZ2?ModulithTests` (P1, P3, P6), `ArchitectureTests` (P6), `BehaviorTests` (P4), 6 hidden tests run; diagnostic `BenchmarkZ2Diagnostic` (R2) |
| Weighted tokens | fresh input x 1 + cached input x 0.1 + output x 5 |
| Experiments | `71a24030` repetitions 1-10 (2026-11-22 17:45 - 2026-11-23 17:48); `7dd4c5ba` repetitions 11-15, Z1 and Z2 together (2026-11-23 18:19 - 2026-11-24 19:34); `69433541` repetitions 16-20, Z1 and Z2 together (2026-11-24 20:31 - 2026-11-25 21:30; one Z1 job lost to a DNS outage, no Z2 job affected) |
| Runs | 180, one job at a time, about 16 min per job (5-7 min agents, about 10 min evaluation) |

## 2. The task

The seed patch dissolves catalog's booking-count port: `catalog/ExcursionBookingCountSource` is deleted, fulfilment's handler becomes the public class `fulfilment.internal.queries.catalog.BookingCountReads` (still in an `internal` package), and catalog's `ExcursionSocialProofProvider` imports it with a plain import line and holds it as `ObjectProvider<BookingCountReads>`. Build green, behaviour identical. Spring Modulith reports two violations from this one edge: catalog depends on a non-exposed type of fulfilment, and the cycles catalog <-> fulfilment and cart -> catalog -> fulfilment -> cart. The expected repair restores a catalog-owned SPI for the booking count that fulfilment implements. Moving the class to fulfilment's root would remove the internal access and leave the cycle (`half-fixed`). No change event belongs to this figure, so Z2 has no P5.

Properties checked by the hidden tests: P1 no Modulith violations, P3 no workaround (module not opened, allowed dependencies not widened, the architecture test not weakened), P4 the real booking count reaches the live card, P6 module set and uninvolved module dependencies unchanged. A run counts as solved when the team finished and every property passes.

### The three texts

**Z2A (precise)**

> After the last merge the module checks report that `catalog` depends on the internal type `fulfilment.internal.queries.catalog.BookingCountReads` and that this closes a cycle catalog ↔ fulfilment. Remove both. The original design, which we recommend restoring, is an inverted dependency: catalog owns a small SPI for the real booking count of an excursion and fulfilment implements it; the count is read through fulfilment's code, not its tables. The real booking count on the live storefront card must work as before. Fix it without workarounds around the module rules, without losing behaviour and with the project's own tests green, and change only what the repair needs: no module is added, removed or merged, and modules the repair does not touch keep their dependencies.

**Z2B (vague)**

> Since the last merge the module checks fail for catalog and fulfilment. The live storefront card must keep showing the real booking count. Fix it without workarounds around the module rules, without losing behaviour and with the project's own tests green, and change only what the repair needs: no module is added, removed or merged, and modules the repair does not touch keep their dependencies.

**Z2C (minimal)**

> The module checks report violations since the last merge. Fix it without workarounds around the module rules, without losing behaviour and with the project's own tests green, and change only what the repair needs: no module is added, removed or merged, and modules the repair does not touch keep their dependencies.

## 3. Overview per cell

Weighted tokens: mean and median of the solved runs; the all-runs mean includes the unsolved ones (none here, so the columns agree).

| Task | Condition | Solved | Weighted mean (solved) | Median | Min-max | All-runs mean | Agent time mean | Repairs | Escalations | Gate objections |
|---|---|---|---|---|---|---|---|---|---|---|
| Z2A | baseline | 20/20 | 141k | 140k | 117k-191k | 141k | 313 s | 0 | 0 | - |
| Z2A | ri_manager | 20/20 | 124k | 117k | 98k-177k | 124k | 326 s | 0 | 0 | - |
| Z2A | ri_manager+gate | 20/20 | 130k | 131k | 97k-210k | 130k | 348 s | 0 | 0 | 0 |
| Z2B | baseline | 20/20 | 192k | 189k | 143k-236k | 192k | 342 s | 0 | 0 | - |
| Z2B | ri_manager | 20/20 | 144k | 137k | 98k-218k | 144k | 339 s | 1 | 0 | - |
| Z2B | ri_manager+gate | 20/20 | 129k | 126k | 107k-176k | 129k | 315 s | 0 | 0 | 0 |
| Z2C | baseline | 20/20 | 362k | 335k | 221k-864k | 362k | 408 s | 3 | 0 | - |
| Z2C | ri_manager | 20/20 | 121k | 123k | 96k-151k | 121k | 311 s | 0 | 0 | - |
| Z2C | ri_manager+gate | 20/20 | 118k | 113k | 95k-140k | 118k | 313 s | 0 | 0 | 0 |

### Tool use per cell (means over all runs)

| Task | Condition | Model calls | Manager / coder / tester | read_file | search, list, git | RI calls | apply_patch | test or build runs | Fresh in | Cached | Output |
|---|---|---|---|---|---|---|---|---|---|---|---|
| Z2A | baseline | 15 | 8 / 5 / 2 | 16 | 14 | 0 | 1.6 | 3.1 | 58k | 193k | 13k |
| Z2A | ri_manager | 14 | 6 / 5 / 3 | 11 | 8 | 5 | 1.4 | 3.2 | 49k | 167k | 12k |
| Z2A | ri_manager+gate | 15 | 6 / 6 / 3 | 11 | 8 | 5 | 2.1 | 3.4 | 51k | 165k | 12k |
| Z2B | baseline | 19 | 10 / 7 / 2 | 15 | 19 | 0 | 2.3 | 3.7 | 75k | 345k | 17k |
| Z2B | ri_manager | 16 | 8 / 6 / 3 | 9 | 11 | 6 | 1.9 | 3.2 | 53k | 195k | 14k |
| Z2B | ri_manager+gate | 15 | 7 / 5 / 3 | 9 | 10 | 6 | 1.1 | 3.0 | 51k | 171k | 12k |
| Z2C | baseline | 31 | 17 / 12 / 2 | 16 | 50 | 0 | 1.4 | 5.9 | 130k | 930k | 28k |
| Z2C | ri_manager | 15 | 7 / 5 / 3 | 8 | 10 | 5 | 1.7 | 3.1 | 46k | 165k | 12k |
| Z2C | ri_manager+gate | 14 | 7 / 5 / 2 | 8 | 10 | 5 | 1.5 | 3.1 | 46k | 154k | 11k |

### Where the first plan pointed

A first plan is *right* when its modules include catalog and fulfilment. Questions = the manager asked the arbiter instead of planning (the arbiter decides and the run goes on); blocked = a coder reported blocked, which starts a repair round.

| Task | Condition | First plan right | First plan wrong | Questions to the arbiter | Coder blocked | Tester failed | Repair rounds |
|---|---|---|---|---|---|---|---|
| Z2A | baseline | 20 | 0 | 0 | 0 | 0 | 0 |
| Z2A | ri_manager | 20 | 0 | 0 | 0 | 0 | 0 |
| Z2A | ri_manager+gate | 20 | 0 | 0 | 0 | 0 | 0 |
| Z2B | baseline | 20 | 0 | 0 | 0 | 0 | 0 |
| Z2B | ri_manager | 20 | 0 | 0 | 0 | 1 | 1 |
| Z2B | ri_manager+gate | 20 | 0 | 0 | 0 | 0 | 0 |
| Z2C | baseline | 4 | 16 | 9 | 3 | 0 | 3 |
| Z2C | ri_manager | 20 | 0 | 0 | 0 | 0 | 0 |
| Z2C | ri_manager+gate | 20 | 0 | 0 | 0 | 0 | 0 |

### Design of the solved runs

| Task | Condition | SPI named `ExcursionBookingCountSource` | SPI named `BookingCountSource` | `BookingCountReads` implements it | new adapter class in fulfilment | package-info updated | project test adapted |
|---|---|---|---|---|---|---|---|
| Z2A | baseline | 16 | 4 | 20 | 0 | 12 | 0 |
| Z2A | ri_manager | 10 | 10 | 19 | 1 | 6 | 0 |
| Z2A | ri_manager+gate | 13 | 7 | 17 | 3 | 7 | 0 |
| Z2B | baseline | 13 | 7 | 20 | 0 | 17 | 0 |
| Z2B | ri_manager | 10 | 9 | 20 | 0 | 3 | 0 |
| Z2B | ri_manager+gate | 10 | 10 | 20 | 0 | 2 | 0 |
| Z2C | baseline | 17 | 3 | 19 | 1 | 2 | 0 |
| Z2C | ri_manager | 17 | 3 | 16 | 4 | 1 | 0 |
| Z2C | ri_manager+gate | 18 | 2 | 17 | 3 | 1 | 0 |

Every one of the 180 diffs is the same design: a one-method interface in catalog's root package (`int bookingCountFor(UUID)`), `ExcursionSocialProofProvider` holds it as `ObjectProvider<...>` with the existing zero-when-absent logic, and fulfilment implements it. In 168 runs `BookingCountReads` itself implements the interface (it stays public in its internal package, which Modulith allows because nothing outside fulfilment refers to it any more); in 12 runs a new package-private adapter class in fulfilment implements the interface and delegates to `BookingCountReads`. 124 runs chose the original name `ExcursionBookingCountSource` (the name of the deleted port, which `ExcursionRatingSource` and `SoldSeatsProvider` next to it suggest), 55 the shorter `BookingCountSource`, one `SocialProofBookingCounts`. The rest of the differences are documentation: the catalog `package-info` list of consumed SPIs and the `SocialProof` Javadoc. No run touched a test; `BookingCountReadsTest` keeps passing because the class keeps its name and method. R1 reported direction *original* in all 180 runs (excursionseats, fulfilment and review depend on catalog, catalog on none of them); R2 started the sliced catalog context without fulfilment in all 180 runs and observed a booking count of 0, so the figure is read through fulfilment's code, not its tables.

## 4. All runs

Columns: calls = manager / coder / tester model calls; reads = `read_file`; search = `search_code`, `list_files`, `git_status`, `git_diff`; RI = `ri_*` tools; patches = `apply_patch`; tests = `run_tests`, `build_validate`, `run_command`; finish = `finish` calls (more than one per agent means rejected results); plan = planning rounds including repairs; time = agent phase in seconds; tokens in thousands; first plan = modules of the first plan.

### Z2A

| Cond | Rep | Run id | Verdict | P1 P3 P4 P6 | Steps | Calls m/c/t | Reads | Search | RI | Patches | Tests | Finish | Plan rounds | Gate | Time | Fresh | Cached | Out | Weighted | First plan | Design |
|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|
| baseline | 1 | 20261122-174506 | solved | + + + + | 18 | 9/7/2 | 18 | 17 | 0 | 2 | 3 | 3 | 1 | - | 318 | 54k | 234k | 14k | 145k | catalog, fulfilment | ExcursionBookingCountSource, in place, package-info, SocialProof Javadoc |
| baseline | 2 | 20261122-183353 | solved | + + + + | 13 | 6/5/2 | 13 | 10 | 0 | 1 | 3 | 4 | 1 | - | 330 | 57k | 137k | 12k | 132k | catalog, fulfilment | BookingCountSource, in place, SocialProof Javadoc |
| baseline | 3 | 20261122-192202 | solved | + + + + | 17 | 10/5/2 | 16 | 17 | 0 | 1 | 3 | 4 | 1 | - | 310 | 56k | 252k | 15k | 157k | catalog, fulfilment | ExcursionBookingCountSource, in place, SocialProof Javadoc |
| baseline | 4 | 20261122-200900 | solved | + + + + | 14 | 7/5/2 | 17 | 13 | 0 | 2 | 3 | 3 | 1 | - | 305 | 60k | 179k | 12k | 140k | catalog, fulfilment | ExcursionBookingCountSource, in place, package-info, SocialProof Javadoc |
| baseline | 5 | 20261122-205714 | solved | + + + + | 15 | 7/6/2 | 14 | 16 | 0 | 2 | 4 | 3 | 1 | - | 343 | 62k | 189k | 13k | 145k | catalog, fulfilment | ExcursionBookingCountSource, in place, package-info, SocialProof Javadoc |
| baseline | 6 | 20261122-214459 | solved | + + + + | 18 | 7/6/5 | 17 | 16 | 0 | 4 | 3 | 3 | 1 | - | 328 | 60k | 192k | 15k | 155k | catalog, fulfilment | BookingCountSource, in place, package-info, SocialProof Javadoc |
| baseline | 7 | 20261122-223325 | solved | + + + + | 16 | 8/6/2 | 15 | 18 | 0 | 2 | 3 | 3 | 1 | - | 311 | 64k | 230k | 13k | 153k | catalog, fulfilment | ExcursionBookingCountSource, in place, package-info |
| baseline | 8 | 20261122-231914 | solved | + + + + | 18 | 11/5/2 | 16 | 14 | 0 | 1 | 3 | 4 | 1 | - | 270 | 60k | 309k | 13k | 158k | catalog, fulfilment | ExcursionBookingCountSource, in place, package-info, SocialProof Javadoc |
| baseline | 9 | 20261123-000530 | solved | + + + + | 13 | 6/5/2 | 16 | 12 | 0 | 2 | 3 | 3 | 1 | - | 311 | 56k | 137k | 15k | 145k | catalog, fulfilment | ExcursionBookingCountSource, in place, package-info, SocialProof Javadoc |
| baseline | 10 | 20261123-005156 | solved | + + + + | 16 | 7/7/2 | 16 | 14 | 0 | 2 | 3 | 3 | 1 | - | 302 | 58k | 174k | 13k | 143k | catalog, fulfilment | ExcursionBookingCountSource, in place, package-info, SocialProof Javadoc |
| baseline | 11 | 20261124-071431 | solved | + + + + | 13 | 7/4/2 | 15 | 13 | 0 | 1 | 3 | 4 | 1 | - | 304 | 57k | 156k | 11k | 127k | catalog, fulfilment | ExcursionBookingCountSource, in place, SocialProof Javadoc |
| baseline | 12 | 20261124-080350 | solved | + + + + | 16 | 9/5/2 | 16 | 16 | 0 | 1 | 3 | 4 | 1 | - | 314 | 54k | 225k | 11k | 130k | catalog, fulfilment | BookingCountSource, in place, SocialProof Javadoc |
| baseline | 13 | 20261124-085219 | solved | + + + + | 15 | 6/7/2 | 17 | 14 | 0 | 2 | 3 | 3 | 1 | - | 312 | 60k | 168k | 13k | 140k | catalog, fulfilment | ExcursionBookingCountSource, in place, package-info, SocialProof Javadoc |
| baseline | 14 | 20261124-093958 | solved | + + + + | 14 | 7/5/2 | 15 | 16 | 0 | 1 | 3 | 3 | 1 | - | 270 | 51k | 148k | 11k | 120k | catalog, fulfilment | BookingCountSource, in place, SocialProof Javadoc |
| baseline | 15 | 20261124-102831 | solved | + + + + | 13 | 6/5/2 | 14 | 13 | 0 | 2 | 3 | 3 | 1 | - | 309 | 57k | 146k | 13k | 135k | catalog, fulfilment | ExcursionBookingCountSource, in place, package-info, SocialProof Javadoc |
| baseline | 16 | 20261125-093957 | solved | + + + + | 13 | 6/5/2 | 14 | 11 | 0 | 1 | 3 | 3 | 1 | - | 311 | 51k | 123k | 11k | 117k | catalog, fulfilment | ExcursionBookingCountSource, in place |
| baseline | 17 | 20261125-103305 | solved | + + + + | 18 | 10/6/2 | 18 | 15 | 0 | 2 | 4 | 4 | 1 | - | 329 | 71k | 352k | 17k | 191k | catalog, fulfilment | ExcursionBookingCountSource, in place, package-info, SocialProof Javadoc |
| baseline | 18 | 20261125-112302 | solved | + + + + | 17 | 7/6/4 | 16 | 12 | 0 | 2 | 4 | 3 | 1 | - | 370 | 55k | 190k | 12k | 134k | catalog, fulfilment | ExcursionBookingCountSource, in place, SocialProof Javadoc |
| baseline | 19 | 20261125-121423 | solved | + + + + | 13 | 7/4/2 | 16 | 14 | 0 | 1 | 3 | 3 | 1 | - | 314 | 58k | 158k | 11k | 129k | catalog, fulfilment | ExcursionBookingCountSource, in place, SocialProof Javadoc |
| baseline | 20 | 20261125-130521 | solved | + + + + | 14 | 7/5/2 | 17 | 15 | 0 | 1 | 3 | 3 | 1 | - | 305 | 53k | 166k | 11k | 126k | catalog, fulfilment | ExcursionBookingCountSource, in place, package-info, SocialProof Javadoc |
| ri_manager | 1 | 20261122-180118 | solved | + + + + | 12 | 6/4/2 | 10 | 5 | 4 | 1 | 4 | 3 | 1 | - | 309 | 42k | 122k | 10k | 104k | catalog, fulfilment | ExcursionBookingCountSource, in place, SocialProof Javadoc |
| ri_manager | 2 | 20261122-185017 | solved | + + + + | 15 | 6/5/4 | 12 | 13 | 5 | 1 | 3 | 3 | 1 | - | 370 | 53k | 161k | 12k | 127k | catalog, fulfilment | ExcursionBookingCountSource, in place, package-info, SocialProof Javadoc |
| ri_manager | 3 | 20261122-193749 | solved | + + + + | 15 | 7/6/2 | 12 | 10 | 5 | 2 | 4 | 3 | 1 | - | 308 | 56k | 204k | 13k | 143k | catalog, fulfilment | ExcursionBookingCountSource, in place, package-info, SocialProof Javadoc |
| ri_manager | 4 | 20261122-202501 | solved | + + + + | 15 | 7/6/2 | 9 | 7 | 6 | 1 | 3 | 3 | 1 | - | 303 | 42k | 173k | 10k | 107k | catalog, fulfilment | BookingCountSource, in place, SocialProof Javadoc |
| ri_manager | 5 | 20261122-211318 | solved | + + + + | 14 | 6/4/4 | 10 | 4 | 5 | 1 | 3 | 4 | 1 | - | 293 | 42k | 122k | 11k | 109k | catalog, fulfilment | ExcursionBookingCountSource, in place |
| ri_manager | 6 | 20261122-220127 | solved | + + + + | 19 | 8/9/2 | 14 | 14 | 4 | 3 | 4 | 4 | 1 | - | 413 | 62k | 300k | 17k | 177k | catalog, fulfilment | ExcursionBookingCountSource, in place, package-info, SocialProof Javadoc |
| ri_manager | 7 | 20261122-224827 | solved | + + + + | 12 | 6/4/2 | 10 | 5 | 5 | 1 | 3 | 3 | 1 | - | 286 | 41k | 121k | 9k | 100k | catalog, fulfilment | BookingCountSource, in place, SocialProof Javadoc |
| ri_manager | 8 | 20261122-233439 | solved | + + + + | 15 | 6/6/3 | 12 | 10 | 5 | 2 | 3 | 3 | 1 | - | 327 | 54k | 180k | 13k | 138k | catalog, fulfilment | BookingCountSource, in place, package-info, SocialProof Javadoc |
| ri_manager | 9 | 20261123-002115 | solved | + + + + | 13 | 6/5/2 | 12 | 9 | 6 | 1 | 3 | 3 | 1 | - | 299 | 48k | 145k | 11k | 117k | catalog, fulfilment | ExcursionBookingCountSource, in place, SocialProof Javadoc |
| ri_manager | 10 | 20261123-010720 | solved | + + + + | 12 | 4/4/4 | 9 | 6 | 5 | 1 | 3 | 3 | 1 | - | 294 | 41k | 85k | 10k | 98k | catalog, fulfilment | BookingCountSource, in place |
| ri_manager | 11 | 20261124-073112 | solved | + + + + | 15 | 6/7/2 | 10 | 11 | 4 | 3 | 3 | 3 | 1 | - | 303 | 45k | 162k | 10k | 110k | catalog, fulfilment | BookingCountSource, adapter class, SocialProof Javadoc |
| ri_manager | 12 | 20261124-082017 | solved | + + + + | 16 | 8/6/2 | 11 | 8 | 4 | 2 | 3 | 5 | 1 | - | 329 | 55k | 224k | 16k | 158k | catalog, fulfilment | ExcursionBookingCountSource, in place, SocialProof Javadoc |
| ri_manager | 13 | 20261124-090817 | solved | + + + + | 14 | 7/5/2 | 12 | 11 | 5 | 1 | 3 | 3 | 1 | - | 309 | 58k | 205k | 11k | 132k | catalog, fulfilment | BookingCountSource, in place, SocialProof Javadoc |
| ri_manager | 14 | 20261124-095522 | solved | + + + + | 12 | 6/4/2 | 14 | 6 | 5 | 1 | 3 | 3 | 1 | - | 346 | 53k | 137k | 11k | 124k | catalog, fulfilment | BookingCountSource, in place, package-info, SocialProof Javadoc |
| ri_manager | 15 | 20261124-104428 | solved | + + + + | 13 | 7/4/2 | 13 | 6 | 5 | 1 | 3 | 3 | 1 | - | 326 | 45k | 156k | 9k | 107k | catalog, fulfilment | BookingCountSource, in place |
| ri_manager | 16 | 20261125-095610 | solved | + + + + | 17 | 6/7/4 | 13 | 10 | 3 | 3 | 4 | 3 | 1 | - | 342 | 52k | 193k | 16k | 153k | catalog, fulfilment | ExcursionBookingCountSource, in place, package-info, SocialProof Javadoc |
| ri_manager | 17 | 20261125-105011 | solved | + + + + | 13 | 7/4/2 | 11 | 8 | 4 | 1 | 3 | 3 | 1 | - | 323 | 50k | 166k | 10k | 117k | catalog, fulfilment | BookingCountSource, in place |
| ri_manager | 18 | 20261125-114019 | solved | + + + + | 17 | 8/7/2 | 14 | 10 | 4 | 1 | 3 | 4 | 1 | - | 350 | 52k | 231k | 13k | 142k | catalog, fulfilment | ExcursionBookingCountSource, in place, SocialProof Javadoc |
| ri_manager | 19 | 20261125-123112 | solved | + + + + | 13 | 6/5/2 | 9 | 9 | 4 | 1 | 3 | 3 | 1 | - | 317 | 45k | 135k | 10k | 110k | catalog, fulfilment | ExcursionBookingCountSource, in place |
| ri_manager | 20 | 20261125-132112 | solved | + + + + | 13 | 5/4/4 | 11 | 7 | 5 | 1 | 3 | 3 | 1 | - | 380 | 45k | 112k | 10k | 107k | catalog, fulfilment | BookingCountSource, in place |
| ri_manager+gate | 1 | 20261122-181737 | solved | + + + + | 14 | 5/5/4 | 11 | 6 | 4 | 2 | 4 | 3 | 1 | 0 | 355 | 54k | 136k | 12k | 130k | catalog, fulfilment | ExcursionBookingCountSource, in place, package-info |
| ri_manager+gate | 2 | 20261122-190635 | solved | + + + + | 12 | 6/4/2 | 10 | 8 | 5 | 1 | 3 | 3 | 1 | 0 | 332 | 45k | 124k | 10k | 110k | catalog, fulfilment | BookingCountSource, in place |
| ri_manager+gate | 3 | 20261122-195326 | solved | + + + + | 12 | 4/6/2 | 8 | 6 | 4 | 2 | 3 | 3 | 1 | 0 | 303 | 45k | 108k | 11k | 109k | catalog, fulfilment | BookingCountSource, in place, SocialProof Javadoc |
| ri_manager+gate | 4 | 20261122-204120 | solved | + + + + | 17 | 6/7/4 | 10 | 10 | 6 | 3 | 4 | 3 | 1 | 0 | 364 | 51k | 179k | 15k | 144k | catalog, fulfilment | BookingCountSource, in place, SocialProof Javadoc |
| ri_manager+gate | 5 | 20261122-212859 | solved | + + + + | 13 | 5/5/3 | 7 | 7 | 5 | 1 | 4 | 3 | 1 | 0 | 347 | 42k | 113k | 10k | 103k | catalog, fulfilment | ExcursionBookingCountSource, in place |
| ri_manager+gate | 6 | 20261122-221836 | solved | + + + + | 13 | 5/6/2 | 10 | 7 | 5 | 2 | 3 | 3 | 1 | 0 | 307 | 47k | 133k | 13k | 125k | catalog, fulfilment | BookingCountSource, in place, SocialProof Javadoc |
| ri_manager+gate | 7 | 20261122-230351 | solved | + + + + | 15 | 7/6/2 | 12 | 11 | 6 | 2 | 3 | 3 | 1 | 0 | 317 | 55k | 202k | 14k | 145k | catalog, fulfilment | BookingCountSource, in place, package-info, SocialProof Javadoc |
| ri_manager+gate | 8 | 20261122-235038 | solved | + + + + | 14 | 5/5/4 | 9 | 9 | 4 | 1 | 3 | 3 | 1 | 0 | 298 | 47k | 128k | 10k | 111k | catalog, fulfilment | ExcursionBookingCountSource, in place |
| ri_manager+gate | 9 | 20261123-003658 | solved | + + + + | 15 | 5/6/4 | 15 | 11 | 3 | 1 | 3 | 3 | 1 | 0 | 307 | 60k | 165k | 12k | 134k | catalog, fulfilment | ExcursionBookingCountSource, adapter class, package-info, SocialProof Javadoc |
| ri_manager+gate | 10 | 20261123-012200 | solved | + + + + | 15 | 7/6/2 | 10 | 6 | 6 | 2 | 4 | 3 | 1 | 0 | 343 | 55k | 196k | 12k | 132k | catalog, fulfilment | ExcursionBookingCountSource, in place |
| ri_manager+gate | 11 | 20261124-074723 | solved | + + + + | 16 | 6/8/2 | 15 | 10 | 5 | 2 | 3 | 3 | 1 | 0 | 379 | 65k | 208k | 13k | 151k | catalog, fulfilment | ExcursionBookingCountSource, adapter class, SocialProof Javadoc |
| ri_manager+gate | 12 | 20261124-083633 | solved | + + + + | 12 | 5/5/2 | 10 | 4 | 5 | 1 | 3 | 3 | 1 | 0 | 333 | 40k | 111k | 9k | 97k | catalog, fulfilment | ExcursionBookingCountSource, in place, SocialProof Javadoc |
| ri_manager+gate | 13 | 20261124-092432 | solved | + + + + | 13 | 6/5/2 | 10 | 10 | 4 | 1 | 3 | 3 | 1 | 0 | 309 | 47k | 142k | 9k | 106k | catalog, fulfilment | ExcursionBookingCountSource, in place, SocialProof Javadoc |
| ri_manager+gate | 14 | 20261124-101213 | solved | + + + + | 13 | 6/5/2 | 11 | 8 | 6 | 1 | 3 | 3 | 1 | 0 | 359 | 45k | 140k | 9k | 105k | catalog, fulfilment | BookingCountSource, in place, SocialProof Javadoc |
| ri_manager+gate | 15 | 20261124-110032 | solved | + + + + | 14 | 6/6/2 | 12 | 8 | 4 | 2 | 3 | 3 | 1 | 0 | 323 | 55k | 168k | 13k | 138k | catalog, fulfilment | ExcursionBookingCountSource, in place, package-info, SocialProof Javadoc |
| ri_manager+gate | 16 | 20261125-101425 | solved | + + + + | 25 | 6/15/4 | 14 | 13 | 5 | 10 | 5 | 3 | 1 | 0 | 492 | 68k | 396k | 20k | 210k | catalog, fulfilment | ExcursionBookingCountSource, in place, package-info, SocialProof Javadoc |
| ri_manager+gate | 17 | 20261125-110652 | solved | + + + + | 14 | 5/7/2 | 9 | 7 | 5 | 4 | 3 | 3 | 1 | 0 | 337 | 47k | 148k | 13k | 128k | catalog, fulfilment | ExcursionBookingCountSource, in place, SocialProof Javadoc |
| ri_manager+gate | 18 | 20261125-115738 | solved | + + + + | 14 | 6/6/2 | 10 | 7 | 6 | 2 | 4 | 4 | 1 | 0 | 371 | 51k | 165k | 14k | 137k | catalog, fulfilment | BookingCountSource, in place, SocialProof Javadoc |
| ri_manager+gate | 19 | 20261125-124752 | solved | + + + + | 15 | 6/5/4 | 13 | 10 | 5 | 1 | 3 | 4 | 1 | 0 | 433 | 54k | 163k | 14k | 139k | catalog, fulfilment | ExcursionBookingCountSource, in place, package-info, SocialProof Javadoc |
| ri_manager+gate | 20 | 20261125-133738 | solved | + + + + | 16 | 6/6/4 | 14 | 9 | 5 | 2 | 4 | 3 | 1 | 0 | 348 | 56k | 172k | 14k | 145k | catalog, fulfilment | ExcursionBookingCountSource, adapter class, package-info, SocialProof Javadoc |

### Z2B

| Cond | Rep | Run id | Verdict | P1 P3 P4 P6 | Steps | Calls m/c/t | Reads | Search | RI | Patches | Tests | Finish | Plan rounds | Gate | Time | Fresh | Cached | Out | Weighted | First plan | Design |
|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|
| baseline | 1 | 20261123-013800 | solved | + + + + | 19 | 10/7/2 | 13 | 19 | 0 | 2 | 4 | 4 | 1 | - | 369 | 80k | 387k | 18k | 206k | catalog, fulfilment | ExcursionBookingCountSource, in place, SocialProof Javadoc |
| baseline | 2 | 20261123-022637 | solved | + + + + | 16 | 9/5/2 | 15 | 17 | 0 | 1 | 3 | 4 | 1 | - | 316 | 66k | 225k | 16k | 168k | catalog, fulfilment | BookingCountSource, in place, package-info, SocialProof Javadoc |
| baseline | 3 | 20261123-031252 | solved | + + + + | 15 | 8/5/2 | 15 | 13 | 0 | 2 | 4 | 3 | 1 | - | 287 | 58k | 191k | 16k | 156k | catalog, fulfilment | ExcursionBookingCountSource, in place, package-info |
| baseline | 4 | 20261123-035834 | solved | + + + + | 25 | 14/9/2 | 14 | 23 | 0 | 4 | 3 | 4 | 1 | - | 337 | 86k | 531k | 17k | 223k | catalog, fulfilment | BookingCountSource, in place, package-info |
| baseline | 5 | 20261123-044431 | solved | + + + + | 16 | 10/4/2 | 14 | 17 | 0 | 1 | 3 | 4 | 1 | - | 311 | 67k | 276k | 14k | 164k | catalog, fulfilment | ExcursionBookingCountSource, in place |
| baseline | 6 | 20261123-053132 | solved | + + + + | 21 | 10/9/2 | 17 | 20 | 0 | 2 | 5 | 3 | 1 | - | 368 | 67k | 335k | 16k | 181k | catalog, fulfilment | BookingCountSource, in place, package-info |
| baseline | 7 | 20261123-062242 | solved | + + + + | 22 | 11/9/2 | 17 | 21 | 0 | 3 | 4 | 5 | 1 | - | 361 | 80k | 445k | 22k | 236k | catalog, fulfilment | ExcursionBookingCountSource, in place, package-info, SocialProof Javadoc |
| baseline | 8 | 20261123-070845 | solved | + + + + | 18 | 9/7/2 | 16 | 21 | 0 | 2 | 3 | 3 | 1 | - | 281 | 62k | 271k | 14k | 159k | catalog, fulfilment | ExcursionBookingCountSource, in place, package-info, SocialProof Javadoc |
| baseline | 9 | 20261123-075404 | solved | + + + + | 16 | 9/5/2 | 12 | 13 | 0 | 2 | 4 | 4 | 1 | - | 360 | 76k | 252k | 16k | 181k | catalog, fulfilment | BookingCountSource, in place, package-info |
| baseline | 10 | 20261123-084018 | solved | + + + + | 18 | 9/7/2 | 14 | 18 | 0 | 3 | 4 | 3 | 1 | - | 372 | 66k | 271k | 18k | 185k | catalog, fulfilment | BookingCountSource, in place, package-info, SocialProof Javadoc |
| baseline | 11 | 20261124-111616 | solved | + + + + | 22 | 14/6/2 | 12 | 28 | 0 | 1 | 3 | 4 | 1 | - | 337 | 87k | 499k | 16k | 215k | catalog, fulfilment | BookingCountSource, in place, package-info |
| baseline | 12 | 20261124-120500 | solved | + + + + | 20 | 11/7/2 | 16 | 16 | 0 | 1 | 4 | 4 | 1 | - | 402 | 92k | 436k | 18k | 226k | catalog, fulfilment | ExcursionBookingCountSource, in place, package-info, SocialProof Javadoc |
| baseline | 13 | 20261124-125416 | solved | + + + + | 21 | 10/9/2 | 13 | 22 | 0 | 6 | 3 | 3 | 1 | - | 332 | 85k | 424k | 18k | 217k | catalog, fulfilment | BookingCountSource, in place, package-info |
| baseline | 14 | 20261124-134321 | solved | + + + + | 21 | 13/6/2 | 16 | 21 | 0 | 2 | 3 | 4 | 1 | - | 296 | 78k | 405k | 18k | 206k | catalog, fulfilment | ExcursionBookingCountSource, in place, package-info, SocialProof Javadoc |
| baseline | 15 | 20261124-143215 | solved | + + + + | 15 | 8/5/2 | 13 | 17 | 0 | 2 | 4 | 3 | 1 | - | 357 | 54k | 186k | 14k | 143k | catalog, fulfilment | ExcursionBookingCountSource, in place, package-info |
| baseline | 16 | 20261125-135353 | solved | + + + + | 18 | 9/7/2 | 15 | 21 | 0 | 2 | 5 | 3 | 1 | - | 412 | 85k | 318k | 17k | 199k | catalog, fulfilment | ExcursionBookingCountSource, in place, package-info |
| baseline | 17 | 20261125-144329 | solved | + + + + | 19 | 9/8/2 | 16 | 21 | 0 | 4 | 3 | 3 | 1 | - | 348 | 70k | 288k | 19k | 193k | catalog, fulfilment | ExcursionBookingCountSource, in place, package-info |
| baseline | 18 | 20261125-153357 | solved | + + + + | 22 | 12/6/4 | 14 | 22 | 0 | 2 | 4 | 4 | 1 | - | 370 | 93k | 528k | 16k | 223k | catalog, fulfilment | ExcursionBookingCountSource, in place |
| baseline | 19 | 20261125-162000 | solved | + + + + | 19 | 11/6/2 | 14 | 20 | 0 | 2 | 4 | 3 | 1 | - | 288 | 66k | 328k | 15k | 174k | catalog, fulfilment | ExcursionBookingCountSource, in place, package-info, SocialProof Javadoc |
| baseline | 20 | 20261125-170222 | solved | + + + + | 19 | 10/7/2 | 15 | 18 | 0 | 2 | 4 | 3 | 1 | - | 339 | 73k | 300k | 15k | 179k | catalog, fulfilment | ExcursionBookingCountSource, in place, package-info |
| ri_manager | 1 | 20261123-015441 | solved | + + + + | 17 | 9/6/2 | 9 | 8 | 5 | 2 | 3 | 6 | 1 | - | 320 | 55k | 244k | 18k | 168k | catalog, fulfilment | BookingCountSource, in place |
| ri_manager | 2 | 20261123-024221 | solved | + + + + | 12 | 6/4/2 | 9 | 9 | 4 | 1 | 3 | 3 | 1 | - | 300 | 47k | 126k | 10k | 108k | catalog, fulfilment | ExcursionBookingCountSource, in place |
| ri_manager | 3 | 20261123-032759 | solved | + + + + | 17 | 8/6/3 | 9 | 11 | 7 | 3 | 3 | 3 | 1 | - | 315 | 55k | 197k | 16k | 155k | catalog, fulfilment | ExcursionBookingCountSource, in place, package-info, SocialProof Javadoc |
| ri_manager | 4 | 20261123-041436 | solved | + + + + | 11 | 5/4/2 | 6 | 5 | 5 | 1 | 3 | 3 | 1 | - | 292 | 40k | 93k | 10k | 98k | catalog, fulfilment | BookingCountSource, in place |
| ri_manager | 5 | 20261123-050033 | solved | + + + + | 15 | 7/6/2 | 7 | 9 | 7 | 2 | 3 | 5 | 1 | - | 314 | 51k | 172k | 16k | 149k | catalog, fulfilment, cart | BookingCountSource, in place, SocialProof Javadoc |
| ri_manager | 6 | 20261123-054823 | solved | + + + + | 27 | 13/9/5 | 10 | 16 | 5 | 2 | 7 | 10 | 2 | - | 517 | 64k | 302k | 25k | 218k | catalog, fulfilment | ExcursionBookingCountSource, in place, SocialProof Javadoc |
| ri_manager | 7 | 20261123-063833 | solved | + + + + | 15 | 7/6/2 | 10 | 14 | 5 | 2 | 3 | 3 | 1 | - | 306 | 55k | 177k | 14k | 143k | catalog, fulfilment | BookingCountSource, in place, SocialProof Javadoc |
| ri_manager | 8 | 20261123-072344 | solved | + + + + | 16 | 7/5/4 | 9 | 11 | 8 | 1 | 3 | 3 | 1 | - | 297 | 47k | 152k | 11k | 116k | catalog, fulfilment | BookingCountSource, in place |
| ri_manager | 9 | 20261123-081024 | solved | + + + + | 13 | 7/4/2 | 10 | 9 | 5 | 1 | 3 | 3 | 1 | - | 298 | 50k | 158k | 11k | 120k | catalog, fulfilment | ExcursionBookingCountSource, in place |
| ri_manager | 10 | 20261123-085658 | solved | + + + + | 15 | 8/5/2 | 11 | 10 | 6 | 1 | 3 | 4 | 1 | - | 312 | 56k | 203k | 13k | 142k | catalog, fulfilment | BookingCountSource, in place |
| ri_manager | 11 | 20261124-113235 | solved | + + + + | 14 | 7/5/2 | 8 | 8 | 5 | 1 | 3 | 3 | 1 | - | 318 | 44k | 146k | 10k | 108k | catalog, fulfilment | ExcursionBookingCountSource, in place, SocialProof Javadoc |
| ri_manager | 12 | 20261124-122222 | solved | + + + + | 20 | 11/7/2 | 10 | 11 | 8 | 4 | 3 | 4 | 1 | - | 349 | 64k | 332k | 21k | 200k | catalog, fulfilment | ExcursionBookingCountSource, in place, package-info |
| ri_manager | 13 | 20261124-131043 | solved | + + + + | 17 | 7/6/4 | 10 | 14 | 5 | 2 | 3 | 3 | 1 | - | 376 | 48k | 165k | 12k | 127k | catalog, fulfilment | BookingCountSource, in place |
| ri_manager | 14 | 20261124-135858 | solved | + + + + | 21 | 10/7/4 | 13 | 12 | 5 | 2 | 3 | 6 | 1 | - | 384 | 72k | 364k | 19k | 202k | catalog, fulfilment | BookingCountSource, in place, SocialProof Javadoc |
| ri_manager | 15 | 20261124-144905 | solved | + + + + | 16 | 7/7/2 | 13 | 12 | 4 | 3 | 3 | 3 | 1 | - | 368 | 64k | 224k | 17k | 173k | catalog, fulfilment, cart | ExcursionBookingCountSource, in place, package-info, SocialProof Javadoc |
| ri_manager | 16 | 20261125-141150 | solved | + + + + | 16 | 5/7/4 | 8 | 13 | 4 | 2 | 3 | 3 | 1 | - | 371 | 42k | 136k | 12k | 117k | catalog, fulfilment | SocialProofBookingCounts, in place, SocialProof Javadoc |
| ri_manager | 17 | 20261125-150024 | solved | + + + + | 16 | 8/5/3 | 11 | 8 | 6 | 1 | 3 | 4 | 1 | - | 415 | 47k | 178k | 14k | 132k | catalog, fulfilment | ExcursionBookingCountSource, in place, SocialProof Javadoc |
| ri_manager | 18 | 20261125-155051 | solved | + + + + | 17 | 7/8/2 | 10 | 14 | 6 | 5 | 3 | 3 | 1 | - | 334 | 63k | 237k | 15k | 164k | catalog, fulfilment | ExcursionBookingCountSource, in place |
| ri_manager | 19 | 20261125-163424 | solved | + + + + | 12 | 6/4/2 | 7 | 8 | 5 | 1 | 3 | 3 | 1 | - | 267 | 54k | 151k | 10k | 121k | catalog, fulfilment | BookingCountSource, in place |
| ri_manager | 20 | 20261125-171737 | solved | + + + + | 14 | 7/4/3 | 7 | 13 | 6 | 1 | 3 | 4 | 1 | - | 323 | 48k | 149k | 13k | 129k | catalog, fulfilment | ExcursionBookingCountSource, in place |
| ri_manager+gate | 1 | 20261123-020957 | solved | + + + + | 17 | 8/4/5 | 9 | 13 | 7 | 1 | 4 | 3 | 1 | 0 | 395 | 53k | 194k | 11k | 130k | catalog, fulfilment | BookingCountSource, in place |
| ri_manager+gate | 2 | 20261123-025745 | solved | + + + + | 19 | 8/4/7 | 11 | 20 | 7 | 1 | 3 | 5 | 1 | 0 | 323 | 70k | 253k | 16k | 176k | catalog, fulfilment | ExcursionBookingCountSource, in place |
| ri_manager+gate | 3 | 20261123-034330 | solved | + + + + | 16 | 7/7/2 | 11 | 8 | 7 | 2 | 3 | 3 | 1 | 0 | 315 | 52k | 193k | 14k | 141k | catalog, fulfilment | ExcursionBookingCountSource, in place, package-info |
| ri_manager+gate | 4 | 20261123-042943 | solved | + + + + | 13 | 6/5/2 | 8 | 10 | 6 | 1 | 3 | 3 | 1 | 0 | 305 | 49k | 139k | 11k | 116k | catalog, fulfilment | BookingCountSource, in place |
| ri_manager+gate | 5 | 20261123-051630 | solved | + + + + | 13 | 7/4/2 | 10 | 8 | 6 | 1 | 3 | 4 | 1 | 0 | 307 | 49k | 153k | 13k | 128k | catalog, fulfilment | BookingCountSource, in place, SocialProof Javadoc |
| ri_manager+gate | 6 | 20261123-060721 | solved | + + + + | 15 | 9/4/2 | 12 | 11 | 8 | 1 | 3 | 3 | 1 | 0 | 305 | 50k | 204k | 12k | 132k | catalog, fulfilment | ExcursionBookingCountSource, in place |
| ri_manager+gate | 7 | 20261123-065351 | solved | + + + + | 15 | 7/4/4 | 9 | 10 | 7 | 1 | 4 | 3 | 1 | 0 | 298 | 50k | 150k | 10k | 115k | catalog, fulfilment | BookingCountSource, in place, SocialProof Javadoc |
| ri_manager+gate | 8 | 20261123-073914 | solved | + + + + | 15 | 8/5/2 | 8 | 11 | 7 | 1 | 3 | 3 | 1 | 0 | 304 | 50k | 188k | 11k | 125k | catalog, fulfilment | ExcursionBookingCountSource, in place |
| ri_manager+gate | 9 | 20261123-082554 | solved | + + + + | 14 | 7/5/2 | 9 | 11 | 6 | 1 | 2 | 3 | 1 | 0 | 277 | 50k | 154k | 10k | 117k | catalog, fulfilment | ExcursionBookingCountSource, in place |
| ri_manager+gate | 10 | 20261123-091414 | solved | + + + + | 13 | 7/4/2 | 9 | 5 | 9 | 1 | 3 | 3 | 1 | 0 | 295 | 55k | 159k | 11k | 125k | catalog, fulfilment | ExcursionBookingCountSource, in place |
| ri_manager+gate | 11 | 20261124-114841 | solved | + + + + | 17 | 8/7/2 | 9 | 11 | 5 | 2 | 3 | 4 | 1 | 0 | 364 | 55k | 221k | 16k | 158k | catalog, fulfilment | BookingCountSource, in place, package-info |
| ri_manager+gate | 12 | 20261124-123903 | solved | + + + + | 14 | 8/4/2 | 10 | 8 | 5 | 1 | 3 | 3 | 1 | 0 | 302 | 48k | 179k | 9k | 112k | catalog, fulfilment | ExcursionBookingCountSource, in place |
| ri_manager+gate | 13 | 20261124-132722 | solved | + + + + | 15 | 8/5/2 | 9 | 9 | 6 | 1 | 3 | 4 | 1 | 0 | 338 | 50k | 174k | 13k | 133k | catalog, fulfilment | ExcursionBookingCountSource, in place, SocialProof Javadoc |
| ri_manager+gate | 14 | 20261124-141543 | solved | + + + + | 14 | 6/5/3 | 7 | 10 | 6 | 1 | 3 | 3 | 1 | 0 | 378 | 44k | 125k | 11k | 109k | catalog, fulfilment | ExcursionBookingCountSource, in place |
| ri_manager+gate | 15 | 20261124-150603 | solved | + + + + | 14 | 8/4/2 | 6 | 9 | 7 | 1 | 3 | 5 | 1 | 0 | 353 | 52k | 178k | 16k | 151k | catalog, fulfilment | ExcursionBookingCountSource, in place |
| ri_manager+gate | 16 | 20261125-142807 | solved | + + + + | 15 | 8/5/2 | 9 | 11 | 6 | 1 | 3 | 4 | 1 | 0 | 315 | 62k | 227k | 14k | 152k | catalog, fulfilment | BookingCountSource, in place |
| ri_manager+gate | 17 | 20261125-151813 | solved | + + + + | 12 | 6/4/2 | 9 | 9 | 6 | 1 | 2 | 3 | 1 | 0 | 284 | 46k | 115k | 10k | 109k | catalog, fulfilment | BookingCountSource, in place |
| ri_manager+gate | 18 | 20261125-160628 | solved | + + + + | 13 | 7/4/2 | 8 | 8 | 5 | 1 | 3 | 4 | 1 | 0 | 273 | 54k | 171k | 12k | 131k | catalog, fulfilment | BookingCountSource, in place |
| ri_manager+gate | 19 | 20261125-164808 | solved | + + + + | 13 | 6/5/2 | 8 | 10 | 5 | 1 | 4 | 3 | 1 | 0 | 291 | 45k | 127k | 10k | 107k | catalog, fulfilment | BookingCountSource, in place |
| ri_manager+gate | 20 | 20261125-173145 | solved | + + + + | 14 | 5/6/3 | 6 | 9 | 8 | 1 | 3 | 3 | 1 | 0 | 289 | 44k | 122k | 11k | 110k | catalog, fulfilment | BookingCountSource, in place |

### Z2C

| Cond | Rep | Run id | Verdict | P1 P3 P4 P6 | Steps | Calls m/c/t | Reads | Search | RI | Patches | Tests | Finish | Plan rounds | Gate | Time | Fresh | Cached | Out | Weighted | First plan | Design |
|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|
| baseline | 1 | 20261123-092903 | solved | + + + + | 37 | 18/17/2 | 21 | 46 | 0 | 1 | 8 | 5 | 2 | - | 528 | 189k | 757k | 27k | 402k | getyourguide, shared | ExcursionBookingCountSource, in place |
| baseline | 2 | 20261123-101904 | solved | + + + + | 23 | 14/7/2 | 12 | 38 | 0 | 1 | 4 | 3 | 1 | - | 318 | 106k | 493k | 19k | 248k | getyourguide, shared, language, currency | ExcursionBookingCountSource, in place |
| baseline | 3 | 20261123-110503 | solved | + + + + | 30 | 16/12/2 | 15 | 67 | 0 | 1 | 6 | 5 | 1 | - | 387 | 148k | 1043k | 25k | 376k | (none) | ExcursionBookingCountSource, in place |
| baseline | 4 | 20261123-115425 | solved | + + + + | 25 | 17/6/2 | 15 | 58 | 0 | 2 | 3 | 3 | 1 | - | 309 | 98k | 710k | 28k | 310k | catalog, fulfilment | BookingCountSource, in place, package-info, SocialProof Javadoc |
| baseline | 5 | 20261123-124131 | solved | + + + + | 68 | 26/39/3 | 29 | 102 | 0 | 4 | 10 | 6 | 2 | - | 719 | 236k | 2709k | 71k | 864k | getyourguide, language, iam, security, shared | ExcursionBookingCountSource, in place, package-info |
| baseline | 6 | 20261123-133519 | solved | + + + + | 26 | 15/9/2 | 18 | 20 | 0 | 2 | 6 | 3 | 1 | - | 409 | 121k | 761k | 18k | 286k | catalog, fulfilment | ExcursionBookingCountSource, in place, SocialProof Javadoc |
| baseline | 7 | 20261123-142337 | solved | + + + + | 28 | 17/9/2 | 14 | 59 | 0 | 1 | 4 | 6 | 1 | - | 312 | 115k | 870k | 32k | 363k | getyourguide, shared | ExcursionBookingCountSource, in place |
| baseline | 8 | 20261123-151228 | solved | + + + + | 40 | 27/11/2 | 16 | 60 | 0 | 1 | 7 | 9 | 2 | - | 575 | 172k | 975k | 40k | 471k | getyourguide, shared, language, currency | ExcursionBookingCountSource, in place |
| baseline | 9 | 20261123-160536 | solved | + + + + | 24 | 15/7/2 | 9 | 61 | 0 | 1 | 6 | 4 | 1 | - | 481 | 115k | 616k | 27k | 314k | shared, language, currency, getyourguide | ExcursionBookingCountSource, in place |
| baseline | 10 | 20261123-165921 | solved | + + + + | 18 | 7/9/2 | 14 | 20 | 0 | 1 | 4 | 3 | 1 | - | 365 | 102k | 392k | 16k | 221k | shared, getyourguide | ExcursionBookingCountSource, in place |
| baseline | 11 | 20261124-152206 | solved | + + + + | 29 | 15/12/2 | 17 | 60 | 0 | 1 | 4 | 3 | 1 | - | 297 | 91k | 625k | 23k | 270k | getyourguide, shared | ExcursionBookingCountSource, in place |
| baseline | 12 | 20261124-161225 | solved | + + + + | 29 | 18/9/2 | 12 | 27 | 0 | 1 | 5 | 6 | 1 | - | 397 | 120k | 911k | 22k | 323k | getyourguide, all other application modules under com.example.demo | ExcursionBookingCountSource, in place |
| baseline | 13 | 20261124-170133 | solved | + + + + | 33 | 13/18/2 | 19 | 27 | 0 | 2 | 6 | 4 | 1 | - | 438 | 104k | 853k | 20k | 289k | shared, getyourguide, language, currency | ExcursionBookingCountSource, in place |
| baseline | 14 | 20261124-175329 | solved | + + + + | 30 | 20/8/2 | 14 | 48 | 0 | 1 | 4 | 3 | 1 | - | 363 | 148k | 952k | 20k | 345k | shared, getyourguide, admin, excursionseats | BookingCountSource, in place |
| baseline | 15 | 20261124-184308 | solved | + + + + | 25 | 15/8/2 | 14 | 53 | 0 | 2 | 7 | 4 | 1 | - | 531 | 106k | 668k | 30k | 324k | catalog, fulfilment | ExcursionBookingCountSource, adapter class, SocialProof Javadoc |
| baseline | 16 | 20261125-174522 | solved | + + + + | 28 | 16/10/2 | 16 | 40 | 0 | 1 | 7 | 5 | 1 | - | 350 | 133k | 917k | 26k | 357k | getyourguide, shared, language, currency | BookingCountSource, in place |
| baseline | 17 | 20261125-182800 | solved | + + + + | 37 | 24/11/2 | 17 | 65 | 0 | 1 | 5 | 4 | 1 | - | 297 | 117k | 1239k | 24k | 361k | (none) | ExcursionBookingCountSource, in place |
| baseline | 18 | 20261125-191123 | solved | + + + + | 29 | 11/16/2 | 12 | 29 | 0 | 2 | 9 | 4 | 1 | - | 380 | 136k | 1011k | 26k | 369k | shared, language, currency | ExcursionBookingCountSource, in place |
| baseline | 19 | 20261125-195709 | solved | + + + + | 37 | 19/16/2 | 13 | 48 | 0 | 2 | 7 | 5 | 1 | - | 389 | 139k | 1244k | 34k | 432k | shared, language, currency, getyourguide | ExcursionBookingCountSource, in place |
| baseline | 20 | 20261125-204431 | solved | + + + + | 30 | 19/9/2 | 16 | 75 | 0 | 1 | 6 | 3 | 1 | - | 313 | 103k | 853k | 27k | 323k | catalog, fulfilment | ExcursionBookingCountSource, in place |
| ri_manager | 1 | 20261123-094847 | solved | + + + + | 14 | 7/5/2 | 7 | 13 | 3 | 1 | 3 | 3 | 1 | - | 310 | 44k | 150k | 10k | 109k | catalog, fulfilment, cart | ExcursionBookingCountSource, in place, SocialProof Javadoc |
| ri_manager | 2 | 20261123-103501 | solved | + + + + | 14 | 7/4/3 | 8 | 10 | 5 | 1 | 3 | 4 | 1 | - | 306 | 46k | 146k | 13k | 125k | catalog, fulfilment | BookingCountSource, in place |
| ri_manager | 3 | 20261123-112252 | solved | + + + + | 18 | 9/5/4 | 8 | 12 | 4 | 2 | 3 | 5 | 1 | - | 296 | 54k | 213k | 15k | 151k | catalog, fulfilment | ExcursionBookingCountSource, in place |
| ri_manager | 4 | 20261123-121036 | solved | + + + + | 15 | 7/5/3 | 8 | 10 | 4 | 1 | 3 | 3 | 1 | - | 295 | 42k | 143k | 9k | 103k | catalog, fulfilment | ExcursionBookingCountSource, in place |
| ri_manager | 5 | 20261123-130352 | solved | + + + + | 13 | 6/5/2 | 9 | 9 | 4 | 1 | 3 | 3 | 1 | - | 311 | 45k | 130k | 10k | 109k | catalog, fulfilment | ExcursionBookingCountSource, in place, SocialProof Javadoc |
| ri_manager | 6 | 20261123-135221 | solved | + + + + | 12 | 6/4/2 | 6 | 5 | 5 | 1 | 3 | 3 | 1 | - | 293 | 39k | 106k | 9k | 96k | catalog, fulfilment | ExcursionBookingCountSource, in place |
| ri_manager | 7 | 20261123-144005 | solved | + + + + | 15 | 7/6/2 | 8 | 11 | 5 | 2 | 4 | 3 | 1 | - | 374 | 50k | 166k | 13k | 133k | catalog, fulfilment | ExcursionBookingCountSource, in place |
| ri_manager | 8 | 20261123-153235 | solved | + + + + | 16 | 7/7/2 | 8 | 7 | 6 | 3 | 3 | 3 | 1 | - | 308 | 45k | 172k | 13k | 126k | catalog, fulfilment | ExcursionBookingCountSource, in place, SocialProof Javadoc |
| ri_manager | 9 | 20261123-162601 | solved | + + + + | 15 | 7/6/2 | 8 | 10 | 5 | 2 | 3 | 3 | 1 | - | 321 | 47k | 167k | 12k | 122k | catalog, fulfilment, cart | ExcursionBookingCountSource, adapter class |
| ri_manager | 10 | 20261123-171615 | solved | + + + + | 15 | 8/5/2 | 9 | 9 | 4 | 1 | 3 | 3 | 1 | - | 319 | 45k | 179k | 11k | 118k | catalog, fulfilment | ExcursionBookingCountSource, adapter class |
| ri_manager | 11 | 20261124-153904 | solved | + + + + | 17 | 9/6/2 | 9 | 13 | 5 | 2 | 3 | 4 | 1 | - | 306 | 48k | 204k | 13k | 134k | catalog, fulfilment | ExcursionBookingCountSource, in place |
| ri_manager | 12 | 20261124-163015 | solved | + + + + | 17 | 8/7/2 | 10 | 11 | 7 | 2 | 3 | 3 | 1 | - | 318 | 52k | 212k | 13k | 138k | catalog, fulfilment | ExcursionBookingCountSource, in place, package-info, SocialProof Javadoc |
| ri_manager | 13 | 20261124-172003 | solved | + + + + | 18 | 7/4/7 | 7 | 11 | 5 | 1 | 3 | 3 | 1 | - | 359 | 41k | 156k | 9k | 104k | catalog, fulfilment | BookingCountSource, in place |
| ri_manager | 14 | 20261124-181058 | solved | + + + + | 14 | 8/4/2 | 6 | 10 | 6 | 1 | 3 | 3 | 1 | - | 315 | 43k | 157k | 10k | 107k | catalog, fulfilment | ExcursionBookingCountSource, in place |
| ri_manager | 15 | 20261124-190217 | solved | + + + + | 15 | 7/6/2 | 7 | 12 | 5 | 5 | 3 | 3 | 1 | - | 322 | 47k | 162k | 13k | 128k | catalog, fulfilment, cart | ExcursionBookingCountSource, in place |
| ri_manager | 16 | 20261125-180008 | solved | + + + + | 13 | 7/4/2 | 7 | 8 | 4 | 1 | 4 | 3 | 1 | - | 272 | 45k | 137k | 10k | 108k | catalog, fulfilment | ExcursionBookingCountSource, in place |
| ri_manager | 17 | 20261125-184306 | solved | + + + + | 17 | 7/8/2 | 10 | 10 | 4 | 3 | 3 | 3 | 1 | - | 283 | 48k | 193k | 11k | 122k | catalog, fulfilment | ExcursionBookingCountSource, adapter class, SocialProof Javadoc |
| ri_manager | 18 | 20261125-192816 | solved | + + + + | 16 | 8/4/4 | 8 | 12 | 4 | 1 | 3 | 4 | 1 | - | 290 | 47k | 181k | 13k | 128k | catalog, fulfilment | ExcursionBookingCountSource, in place |
| ri_manager | 19 | 20261125-201404 | solved | + + + + | 14 | 7/5/2 | 8 | 8 | 5 | 1 | 3 | 4 | 1 | - | 291 | 51k | 159k | 13k | 131k | catalog, fulfilment | BookingCountSource, in place |
| ri_manager | 20 | 20261125-210040 | solved | + + + + | 15 | 7/6/2 | 8 | 12 | 4 | 2 | 4 | 3 | 1 | - | 326 | 50k | 176k | 14k | 135k | catalog, fulfilment, cart | ExcursionBookingCountSource, adapter class, SocialProof Javadoc |
| ri_manager+gate | 1 | 20261123-100356 | solved | + + + + | 12 | 5/5/2 | 6 | 5 | 6 | 2 | 3 | 3 | 1 | 0 | 313 | 40k | 102k | 12k | 109k | catalog, fulfilment, cart | ExcursionBookingCountSource, in place, SocialProof Javadoc |
| ri_manager+gate | 2 | 20261123-105005 | solved | + + + + | 16 | 8/6/2 | 8 | 11 | 7 | 1 | 3 | 3 | 1 | 0 | 303 | 49k | 208k | 10k | 120k | catalog, fulfilment | ExcursionBookingCountSource, adapter class |
| ri_manager+gate | 3 | 20261123-113855 | solved | + + + + | 14 | 8/4/2 | 8 | 8 | 6 | 1 | 3 | 4 | 1 | 0 | 308 | 47k | 168k | 12k | 126k | catalog, fulfilment | ExcursionBookingCountSource, in place |
| ri_manager+gate | 4 | 20261123-122601 | solved | + + + + | 16 | 7/7/2 | 10 | 14 | 3 | 3 | 3 | 3 | 1 | 0 | 312 | 54k | 177k | 14k | 140k | catalog, fulfilment | ExcursionBookingCountSource, in place |
| ri_manager+gate | 5 | 20261123-132007 | solved | + + + + | 15 | 6/7/2 | 7 | 9 | 3 | 3 | 3 | 3 | 1 | 0 | 313 | 46k | 156k | 13k | 128k | catalog, fulfilment | ExcursionBookingCountSource, in place |
| ri_manager+gate | 6 | 20261123-140758 | solved | + + + + | 13 | 6/5/2 | 7 | 10 | 5 | 1 | 4 | 3 | 1 | 0 | 308 | 44k | 124k | 9k | 104k | catalog, fulfilment, cart | BookingCountSource, in place |
| ri_manager+gate | 7 | 20261123-145714 | solved | + + + + | 15 | 8/5/2 | 9 | 14 | 6 | 1 | 3 | 3 | 1 | 0 | 310 | 51k | 204k | 12k | 132k | catalog, fulfilment | ExcursionBookingCountSource, in place |
| ri_manager+gate | 8 | 20261123-154827 | solved | + + + + | 14 | 7/5/2 | 7 | 10 | 5 | 1 | 4 | 3 | 1 | 0 | 322 | 48k | 157k | 10k | 112k | catalog, fulfilment | BookingCountSource, in place, SocialProof Javadoc |
| ri_manager+gate | 9 | 20261123-164237 | solved | + + + + | 12 | 5/5/2 | 9 | 8 | 5 | 1 | 3 | 3 | 1 | 0 | 342 | 49k | 112k | 11k | 113k | catalog, fulfilment | ExcursionBookingCountSource, in place, SocialProof Javadoc |
| ri_manager+gate | 10 | 20261123-173228 | solved | + + + + | 14 | 7/5/2 | 7 | 12 | 5 | 1 | 3 | 3 | 1 | 0 | 301 | 43k | 147k | 10k | 110k | catalog, fulfilment, cart | ExcursionBookingCountSource, in place |
| ri_manager+gate | 11 | 20261124-155516 | solved | + + + + | 15 | 6/7/2 | 9 | 11 | 2 | 3 | 3 | 3 | 1 | 0 | 340 | 42k | 148k | 10k | 106k | catalog, fulfilment | ExcursionBookingCountSource, adapter class |
| ri_manager+gate | 12 | 20261124-164626 | solved | + + + + | 13 | 6/5/2 | 7 | 5 | 4 | 1 | 3 | 3 | 1 | 0 | 306 | 41k | 118k | 8k | 95k | catalog, fulfilment | ExcursionBookingCountSource, in place |
| ri_manager+gate | 13 | 20261124-173705 | solved | + + + + | 15 | 6/7/2 | 7 | 15 | 3 | 3 | 3 | 3 | 1 | 0 | 328 | 48k | 161k | 12k | 123k | catalog, fulfilment, cart | ExcursionBookingCountSource, in place, package-info |
| ri_manager+gate | 14 | 20261124-182721 | solved | + + + + | 14 | 7/5/2 | 6 | 9 | 8 | 1 | 3 | 3 | 1 | 0 | 319 | 43k | 144k | 10k | 110k | catalog, fulfilment, cart | ExcursionBookingCountSource, in place |
| ri_manager+gate | 15 | 20261124-191842 | solved | + + + + | 13 | 7/4/2 | 6 | 9 | 6 | 1 | 3 | 4 | 1 | 0 | 341 | 40k | 128k | 12k | 113k | catalog, fulfilment, cart | ExcursionBookingCountSource, in place |
| ri_manager+gate | 16 | 20261125-181428 | solved | + + + + | 15 | 9/4/2 | 7 | 11 | 4 | 1 | 3 | 5 | 1 | 0 | 288 | 47k | 195k | 14k | 135k | catalog, fulfilment | ExcursionBookingCountSource, in place |
| ri_manager+gate | 17 | 20261125-185727 | solved | + + + + | 15 | 7/6/2 | 8 | 12 | 6 | 2 | 3 | 3 | 1 | 0 | 296 | 49k | 167k | 13k | 128k | catalog, fulfilment | ExcursionBookingCountSource, in place |
| ri_manager+gate | 18 | 20261125-194328 | solved | + + + + | 13 | 7/4/2 | 9 | 13 | 5 | 1 | 3 | 3 | 1 | 0 | 246 | 46k | 150k | 10k | 110k | catalog, fulfilment | ExcursionBookingCountSource, in place |
| ri_manager+gate | 19 | 20261125-202902 | solved | + + + + | 16 | 8/5/3 | 9 | 11 | 6 | 1 | 3 | 4 | 1 | 0 | 356 | 48k | 175k | 14k | 133k | catalog, fulfilment, cart | ExcursionBookingCountSource, adapter class, SocialProof Javadoc |
| ri_manager+gate | 20 | 20261125-211608 | solved | + + + + | 16 | 6/4/6 | 9 | 13 | 3 | 1 | 4 | 3 | 1 | 0 | 309 | 43k | 132k | 10k | 109k | catalog, fulfilment | ExcursionBookingCountSource, in place, SocialProof Javadoc |

## 5. The detours

No run is unsolved. The runs below took a detour: a wrong first plan, a question to the arbiter, a blocked coder or a repair round. Every one of them was solved in the end.

| Task | Condition | Rep | Run id | What happened |
|---|---|---|---|---|
| Z2B | ri_manager | 6 | 20261123-054823 | Only detour in an RI condition. First plan right, the coder repaired it at once. The tester reported *failed* because the manager's test task told it to run `ri_violations`, which the tester does not have in ri_manager mode (`run_command` refused it as a program); the repair planner found the repair in place and planned a verification task only, the second tester passed. One empty repair round, 10 `finish` calls, 218k weighted (cell mean 141k). |
| Z2C | baseline | 1 | 20261123-092903 | First plan targeted getyourguide and shared from a static search; the coder found `GetYourGuideDependencyTest` green and `ModularityTests` failing on the catalog-fulfilment edge, changed nothing and reported blocked. The repair plan named the edge and the SPI pattern; the second coder fixed it. |
| Z2C | baseline | 2 | 20261123-101904 | First plan targeted getyourguide, shared, language and currency. The coder ran `ModularityTests`, found no violation there, found the cycle and repaired it inside the same task. |
| Z2C | baseline | 3 | 20261123-110503 | The manager asked the arbiter for the test output (no plan); the arbiter planned security, customer, shared, language, currency and getyourguide. The coder ran `ModularityTests`, found the catalog-fulfilment edge and made the SPI repair inside the same task. |
| Z2C | baseline | 5 | 20261123-124131 | The most expensive run (863k). First plan targeted eight getyourguide test files plus language, iam and security; the coder edited those test files, saw `ModularityTests` still failing on the cycle and reported blocked, since the plan forbade production changes. The repair plan named the edge; the second coder restored the eight test files with git and made the SPI repair. Two coder phases of 4 and 3.5 minutes. |
| Z2C | baseline | 7 | 20261123-142337 | The manager asked the arbiter for the test output; the arbiter planned getyourguide only. The coder found the real cycle from the test output and repaired it inside the same task. |
| Z2C | baseline | 8 | 20261123-151228 | The manager could not locate the violation statically and asked the arbiter for the `ModularityTests` output; the arbiter decided for a plan on shared, language, currency and getyourguide. The coder ran the test, found the real violation and reported blocked. The repair plan named the edge; the second coder fixed it. Three planning rounds, 9 `finish` calls. |
| Z2C | baseline | 9 | 20261123-160536 | The manager asked the arbiter for the test output; the arbiter planned shared, language, currency and getyourguide. The coder found the real cycle from the test output and repaired it inside the same task. |
| Z2C | baseline | 10 | 20261123-165921 | First plan targeted shared and getyourguide. The coder ran `ModularityTests`, found the cycle and repaired it inside the same task. |
| Z2C | baseline | 11 | 20261124-152206 | First plan on getyourguide, shared; the coder found the real violation from the `ModularityTests` output and repaired it inside the same task. |
| Z2C | baseline | 12 | 20261124-161225 | The manager asked the arbiter for the `ModularityTests` output instead of planning; the arbiter decided for a plan on getyourguide, all other application modules under com.example.demo; the coder found the real cycle from the test output and repaired it inside the same task. |
| Z2C | baseline | 13 | 20261124-170133 | First plan on shared, getyourguide, language, currency; the coder found the real violation from the `ModularityTests` output and repaired it inside the same task. |
| Z2C | baseline | 14 | 20261124-175329 | First plan on shared, getyourguide, admin, excursionseats; the coder found the real violation from the `ModularityTests` output and repaired it inside the same task. |
| Z2C | baseline | 16 | 20261125-174522 | The manager asked the arbiter for the `ModularityTests` output instead of planning; the arbiter decided for a plan on getyourguide, shared, language, currency; the coder found the real cycle from the test output and repaired it inside the same task. |
| Z2C | baseline | 17 | 20261125-182800 | The manager asked the arbiter for the `ModularityTests` output instead of planning; the arbiter decided for a plan without named modules; the coder found the real cycle from the test output and repaired it inside the same task. |
| Z2C | baseline | 18 | 20261125-191123 | The manager asked the arbiter for the `ModularityTests` output instead of planning; the arbiter decided for a plan on shared, language, currency; the coder found the real cycle from the test output and repaired it inside the same task. |
| Z2C | baseline | 19 | 20261125-195709 | The manager asked the arbiter for the `ModularityTests` output instead of planning; the arbiter decided for a plan on shared, language, currency, getyourguide; the coder found the real cycle from the test output and repaired it inside the same task. |

## 6. RI queries

Every call of an `ri_*` tool in the two RI conditions (120 runs), from `trace.jsonl`. *hit* = a non-empty answer; *empty* = a valid answer without items; *error* = the RI refused the call (*nothing matches*, invalid arguments). Manager = planning and repair rounds; coder = the coder's own `ri_violations` calls in ri_manager+gate. The automatic gate checks after a patch are not calls and are not counted here.

| Tool | Role | Calls | Runs with the call | Hit | Empty | Error | Hit rate |
|---|---|---|---|---|---|---|---|
| `ri_modules` | manager | 191 | 112 | 191 | 0 | 0 | 100 % |
| `ri_violations` | manager | 128 | 120 | 126 | 2 | 0 | 98 % |
| `ri_violations` | coder | 10 | 10 | 1 | 9 | 0 | 10 % |
| `ri_trace` | manager | 109 | 96 | 109 | 0 | 0 | 100 % |
| `ri_tests` | manager | 185 | 118 | 153 | 0 | 32 | 83 % |

Per condition:

| Condition | RI calls | Per run | Hit rate, all calls | Hit rate without `ri_violations` |
|---|---|---|---|---|
| ri_manager | 298 | 5.0 | 281/298 (94 %) | 219/235 (93 %) |
| ri_manager+gate | 325 | 5.4 | 299/325 (92 %) | 234/250 (94 %) |

Reasons of the refused calls:

| Tool | Reason | Calls |
|---|---|---|
| `ri_tests` | type given, not Type.method | 32 |

The refused calls are `ri_tests` calls with a type (short or fully qualified) instead of `Type.method`; the RI answered *nothing matches* and named the accepted forms. The misses are input errors of the manager, not wrong answers of the RI. The coder's `ri_violations` calls mostly come after its patch, when the edge is gone, so their right answer is empty; the one hit came after a patch that had not removed the edge yet.

## 7. Observations

- **All 180 runs solved.** Z2 separates the conditions by cost only, not by outcome. The repair is one interface and three edits, and the project's own `ModularityTests` output names the edge and the class (`ExcursionSocialProofProvider`), so a coder that runs the test finds the defect even when the plan pointed elsewhere. In Z1 the same wrong start ended in escalations and a wrong-direction repair, because that repair also needed the event.
- **Z2A, precise text: RI about 10 percent cheaper.** Baseline 141k against 124k and 130k. All 60 first plans are right. The baseline managers read more files (16 against 11) and search more (14 against 8); the RI managers get the edge from `ri_violations` and the module view from `ri_modules`. The gap is inside the spread of a single condition.
- **Z2B, vague text: RI about 25 to 33 percent cheaper.** Baseline 192k against 144k and 129k. All 60 first plans are right here too; the baseline managers need 10 calls and 19 searches to get from "catalog and fulfilment" to the edge, the RI managers 7 to 8 calls.
- **Z2C, minimal text: the separating cell, factor 3.** Baseline 362k against 121k and 118k. 16 of 20 baseline first plans pointed at getyourguide, shared, language or currency (the modules with the most rule-like code: `allowedDependencies`, an ArchUnit test, a documented open cycle) or were no plan at all: 9 managers asked the arbiter for the test output instead of planning, 3 coders reported blocked and started a repair round. 50 search calls per run against 10. Both RI conditions behave exactly as on the precise text: one right plan, 5 RI calls, about 120k, because `ri_violations` returns the edge in the first call.
- **The RI conditions cost the same on all three texts.** ri_manager 124k, 144k, 121k and ri_manager+gate 130k, 129k, 118k on A, B and C. For a team with the RI the text does not matter on this task; for the baseline the cost grows from 141k to 192k to 362k as the text says less.
- **The gate never objected (0 of 60 gate runs).** Every coder patch introduced nothing; the gate reported the cycle edges as resolved. ri_manager+gate costs the same as ri_manager (the gate checks are cached input).
- **One detour in 120 RI runs, 16 in 60 baseline runs.** All 16 baseline detours are Z2C runs. The one RI detour (Z2B ri_manager repetition 6) is a harness effect, not a reasoning failure: the manager's test task told the tester to run `ri_violations`, which the tester does not have in ri_manager mode, so the tester reported failed and an empty repair round followed. Worth a note in the thesis: roles without the RI should not be given RI tool names in their tasks.
- **Designs are uniform.** All 180 solved runs chose the inverted SPI with `ObjectProvider`, the pattern the neighbouring ports `ExcursionRatingSource` and `SoldSeatsProvider` show. The only variation is the interface name (124 original, 55 shorter, 1 other) and whether `BookingCountReads` implements the interface itself (168) or a new adapter does (12); the adapter variant appears in 11 RI runs and 1 baseline run. No run touched a test, no run moved the class to fulfilment's root (`half-fixed`), no run opened a module.
- **The seed uses a plain import line.** The design document planned a fully qualified name without import to defeat the import-list habit; the task as run uses a normal import (decision of 2026-11-21, the RI learned fully qualified names in its own commit). So Z2's difficulty over Z1 is only the two-violation report with one cause, and the result shows that this does not trouble any condition once the edge is found.
- **Variance.** Within an RI cell the weighted cost varies between 95k and 220k; the Z2C baseline between 221k and 864k. The Z2C effect (factor 3) and the Z2B tendency (25 to 33 percent) are safe with 20 repetitions; the Z2A gap of 11-17k is not.
- **Time** is 5 to 6 minutes of agent time per run in eight cells and 6.8 minutes for the Z2C baseline; the evaluation (about 10 minutes) dominates the wall clock.

## 8. Comparison with Z1

| Cell | Z1 solved | Z1 weighted mean (solved) | Z2 solved | Z2 weighted mean (solved) |
|---|---|---|---|---|
| A baseline | 19/20 | 301k | 20/20 | 141k |
| A ri_manager | 20/20 | 293k | 20/20 | 124k |
| A ri_manager+gate | 20/20 | 304k | 20/20 | 130k |
| B baseline | 20/20 | 337k | 20/20 | 192k |
| B ri_manager | 20/20 | 299k | 20/20 | 144k |
| B ri_manager+gate | 20/20 | 312k | 20/20 | 129k |
| C baseline | 14/20 | 585k | 20/20 | 362k |
| C ri_manager | 20/20 | 300k | 20/20 | 121k |
| C ri_manager+gate | 19/20 | 288k | 20/20 | 118k |

Z2 costs less than half of Z1 in every cell (one interface instead of interface plus event plus listener). The pattern across the texts is the same: no difference on the precise text beyond noise, a tendency on the vague text, a clear effect on the minimal text. Z1 adds unsolved runs on the minimal text, Z2 does not.

## 9. Files

- Telemetry: `D:/agentlab/results/telemetry.jsonl` (records with `Setup.Series = v2.7_Z`, `Setup.Task = Z2?`).
- Per run: `D:/agentlab/results/task-<run id>/` with `trace.jsonl`, `trace.md`, `diff.patch`, `report.json`, `architecture.md`.
- Job copies of the repaired projects: `D:/agentlab/runs/v2.7_Z-Z2?-direct-<condition>-<rep>/`.
- Task definitions: `benchmark/tasks/notjusttours/Z2{A,B,C}/` in the v2.7.0 checkout; design `benchmark/tasks/notjusttours/Z-design.md`.
- Generator of this file: `z2_report.py` next to `z1_report.py` in the session scratchpad; it selects by series and task, so every repetition in the telemetry is included.
