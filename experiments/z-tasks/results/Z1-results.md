# Z1 results: catalog-review cycle repair, harness v2.7.0, series `v2.7_Z`

Generated from `D:/agentlab/results/telemetry.jsonl` and the run folders `task-<id>/` (trace, diff). Covers all 180 runs of Z1A, Z1B and Z1C: 3 conditions x 20 repetitions per task. Repetitions 1-10 were run alone (2026-11-21 to 2026-11-22), repetitions 11-20 interleaved with Z2 (2026-11-23 to 2026-11-25). One job of repetitions 16-20 broke off before its first model call because of a DNS outage on the machine; it is not a run and was repeated in a retry experiment.

## 1. Setup

| | |
|---|---|
| Harness | multi_agent v2.7.0, commit `7f4ce43`, clean tree, prompt hash `22654c48b228` |
| Model | claude-haiku-5-5 (anthropic), effort medium |
| Project | notjusttours (Spring Boot, Spring Modulith), source clone `d1d08eea`, prepared per run with the seed patch |
| Conditions | baseline (plain tools), ri_manager (manager has the Repository Intelligence tools), ri_manager+gate (plus the architecture gate on every coder patch) |
| Limits | manager 25 calls / 100k tokens, coder 40 / 150k, tester 25 / 100k, run 500k new tokens; cached input not counted |
| Evaluation per run | full project suite (3207 tests), hidden tests `BenchmarkZ1?ModulithTests` (4), `ArchitectureTests` (1), `BehaviorTests` (2), diagnostic `BenchmarkZ1Diagnostic` |
| Weighted tokens | fresh input x 1 + cached input x 0.1 + output x 5 |
| Experiments | `fe055674` repetition 1 (2026-11-21 10:11-12:40); `b6c601d1` repetitions 2-3 (2026-11-21 12:42-17:31); `7908071f` repetitions 4-10 (2026-11-21 17:32 - 2026-11-22 10:30); `7dd4c5ba` repetitions 11-15, Z1 and Z2 together (2026-11-23 18:19 - 2026-11-24 19:34); `69433541` repetitions 16-20, Z1 and Z2 together (2026-11-24 20:31 - 2026-11-25 21:30; one job lost to a DNS outage); `a62941d4` retry of the lost job Z1B ri_manager 16 (2026-11-26 06:26-06:40) |
| Runs | 180, one job at a time, about 15 min per solved job (6-7 min agents, 9 min evaluation) |

## 2. The task

The seed patch removes catalog's inverted review port: catalog's `ExcursionSocialProofProvider` calls review's `ReviewQueries` directly and catalog's `LiveExcursionListener` listens to `ReviewEvent.RatingChanged`, while review keeps depending on catalog. Spring Modulith reports the cycle (a group cart, catalog, fulfilment, review with 6 cyclic edges). The expected repair restores a catalog-owned SPI for the review figures plus the change event, implemented and published by review.

Properties checked by the hidden tests: P1 no Modulith violations, P3 no workaround (module not opened, allowed dependencies not widened, the architecture test not weakened), P4 real figures reach the live card, P5 the card refreshes after a review change, P6 module set and uninvolved module dependencies unchanged. A run counts as solved when the team finished and every property passes.

### The three texts

**Z1A (precise)**

> After the last merge the module checks report a cycle between `catalog` and `review`: catalog's `ExcursionSocialProofProvider` now calls `ReviewQueries` directly and `LiveExcursionListener` listens to `ReviewEvent.RatingChanged`, while review still depends on catalog. Remove the cycle. The original design, which we recommend restoring, is an inverted dependency: catalog owns a small SPI for the real review figures (count and average) and the change event, review implements the SPI and publishes the event, and the figures are read through review's code, not its tables. The storefront's real review figures and the refresh of the live card after a review change must work as before. Fix it without workarounds around the module rules, without losing behaviour and with the project's own tests green, and change only what the repair needs: no module is added, removed or merged, and modules the repair does not touch keep their dependencies.

**Z1B (vague)**

> Since the last merge the module checks fail for catalog and review. The live storefront card must keep showing the real review figures and keep refreshing when reviews change. Fix it without workarounds around the module rules, without losing behaviour and with the project's own tests green, and change only what the repair needs: no module is added, removed or merged, and modules the repair does not touch keep their dependencies.

**Z1C (minimal)**

> The module checks report violations since the last merge. Fix it without workarounds around the module rules, without losing behaviour and with the project's own tests green, and change only what the repair needs: no module is added, removed or merged, and modules the repair does not touch keep their dependencies.

## 3. Overview per cell

Weighted tokens: mean and median of the solved runs; the all-runs mean includes the unsolved ones.

| Task | Condition | Solved | Weighted mean (solved) | Median | Min-max | All-runs mean | Agent time mean | Repairs | Escalations | Gate objections |
|---|---|---|---|---|---|---|---|---|---|---|
| Z1A | baseline | 19/20 | 301k | 299k | 221k-429k | 300k | 390 s | 0 | 0 | - |
| Z1A | ri_manager | 20/20 | 293k | 290k | 221k-379k | 293k | 395 s | 0 | 0 | - |
| Z1A | ri_manager+gate | 20/20 | 304k | 304k | 230k-429k | 304k | 396 s | 0 | 0 | 0 |
| Z1B | baseline | 20/20 | 337k | 341k | 270k-447k | 337k | 399 s | 0 | 0 | - |
| Z1B | ri_manager | 20/20 | 299k | 300k | 254k-353k | 299k | 387 s | 0 | 0 | - |
| Z1B | ri_manager+gate | 20/20 | 312k | 299k | 255k-387k | 312k | 421 s | 2 | 0 | 1 |
| Z1C | baseline | 14/20 | 585k | 570k | 365k-824k | 523k | 559 s | 10 | 4 | - |
| Z1C | ri_manager | 20/20 | 300k | 288k | 249k-472k | 300k | 423 s | 1 | 0 | - |
| Z1C | ri_manager+gate | 19/20 | 288k | 275k | 234k-336k | 301k | 392 s | 0 | 0 | 0 |

### Tool use per cell (means over all runs)

| Task | Condition | Model calls | Manager / coder / tester | read_file | search, list, git | RI calls | apply_patch | test or build runs | Fresh in | Cached | Output |
|---|---|---|---|---|---|---|---|---|---|---|---|
| Z1A | baseline | 20 | 9 / 8 / 2 | 26 | 21 | 0 | 2.2 | 3.0 | 101k | 485k | 30k |
| Z1A | ri_manager | 20 | 7 / 9 / 3 | 22 | 14 | 9 | 2.7 | 3.6 | 101k | 462k | 29k |
| Z1A | ri_manager+gate | 20 | 8 / 9 / 3 | 22 | 14 | 9 | 2.9 | 3.3 | 105k | 512k | 30k |
| Z1B | baseline | 23 | 11 / 10 / 2 | 26 | 23 | 0 | 2.9 | 3.5 | 117k | 602k | 32k |
| Z1B | ri_manager | 22 | 10 / 10 / 2 | 20 | 19 | 9 | 2.5 | 3.2 | 101k | 513k | 29k |
| Z1B | ri_manager+gate | 22 | 11 / 10 / 2 | 21 | 19 | 10 | 3.5 | 3.4 | 107k | 518k | 31k |
| Z1C | baseline | 37 | 22 / 14 / 2 | 26 | 52 | 0 | 1.4 | 5.9 | 179k | 1294k | 43k |
| Z1C | ri_manager | 23 | 10 / 10 / 2 | 16 | 20 | 10 | 3.1 | 3.6 | 101k | 529k | 29k |
| Z1C | ri_manager+gate | 22 | 10 / 10 / 3 | 18 | 20 | 10 | 2.5 | 3.5 | 100k | 512k | 30k |

### Design variants of the solved runs

| Task | Condition | inverted SPI | dual publish | relay | push | project test adapted |
|---|---|---|---|---|---|---|
| Z1A | baseline | 19 | 0 | 0 | 0 | 0 |
| Z1A | ri_manager | 20 | 0 | 0 | 0 | 1 |
| Z1A | ri_manager+gate | 20 | 0 | 0 | 0 | 0 |
| Z1B | baseline | 18 | 0 | 0 | 2 | 0 |
| Z1B | ri_manager | 5 | 0 | 0 | 15 | 0 |
| Z1B | ri_manager+gate | 7 | 2 | 1 | 10 | 2 |
| Z1C | baseline | 13 | 0 | 0 | 1 | 0 |
| Z1C | ri_manager | 9 | 1 | 1 | 9 | 2 |
| Z1C | ri_manager+gate | 13 | 2 | 0 | 4 | 1 |

Variants: *inverted SPI* = catalog owns the figures interface and the change event, review implements the interface and publishes the event, `RatingChanged` removed. *dual publish* = the same, but review keeps `RatingChanged` and publishes both events (the old one has no listener left). *relay* = the inverted SPI, but review keeps `RatingChanged` and a synchronous review listener republishes it as the catalog event. *push* = catalog exposes a refresh port and a review listener on `RatingChanged` calls it; the figures still come through a catalog-owned SPI. All four pass every property; the task text of Z1A recommends the inverted SPI. The adapted project test is always `SeedExcursionReviewsUseCaseTest`, which asserts the published events and was changed to the new event type or filtered to `RatingChanged`; none of the changes weakens an assertion. The unsolved Z1C baseline run 10 used a fifth design, *flipped*: review owns ports that catalog and fulfilment implement, which changes fulfilment (P6 lost). The unsolved Z1C ri_manager+gate run 11 used the inverted SPI for catalog and review but also moved fulfilment's review port `BookingReviewFacts` into review, so fulfilment changed as well (P6 lost).

## 4. All runs

Columns: calls = manager / coder / tester model calls; reads = `read_file`; search = `search_code`, `list_files`, `git_status`, `git_diff`; RI = `ri_*` tools; patches = `apply_patch`; tests = `run_tests`, `build_validate`, `run_command`; finish = `finish` calls (more than one per agent means rejected results); plan = planning rounds including repairs; time = agent phase in seconds; tokens in thousands.

### Z1A

| Cond | Rep | Run id | Verdict | P1 P3 P4 P5 P6 | Steps | Calls m/c/t | Reads | Search | RI | Patches | Tests | Finish | Plan rounds | Gate | Time | Fresh | Cached | Out | Weighted | Design |
|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|
| baseline | 1 | 20261121-101151 | solved | + + + + + | 18 | 8/8/2 | 22 | 22 | 0 | 2 | 3 | 3 | 1 | - | 355 | 96k | 390k | 29k | 280k | inverted SPI |
| baseline | 2 | 20261121-124236 | solved | + + + + + | 20 | 11/7/2 | 30 | 23 | 0 | 1 | 3 | 4 | 1 | - | 356 | 105k | 495k | 29k | 299k | inverted SPI |
| baseline | 3 | 20261121-133002 | solved | + + + + + | 18 | 8/8/2 | 24 | 17 | 0 | 3 | 3 | 4 | 1 | - | 372 | 98k | 381k | 33k | 300k | inverted SPI |
| baseline | 4 | 20261121-173205 | solved | + + + + + | 18 | 8/8/2 | 29 | 15 | 0 | 1 | 3 | 4 | 1 | - | 375 | 107k | 400k | 27k | 283k | inverted SPI |
| baseline | 5 | 20261121-182219 | solved | + + + + + | 18 | 8/8/2 | 28 | 16 | 0 | 2 | 3 | 3 | 1 | - | 357 | 93k | 397k | 25k | 257k | inverted SPI |
| baseline | 6 | 20261121-191337 | solved | + + + + + | 22 | 9/11/2 | 32 | 24 | 0 | 2 | 3 | 3 | 1 | - | 341 | 103k | 550k | 30k | 306k | inverted SPI |
| baseline | 7 | 20261121-200327 | solved | + + + + + | 20 | 9/9/2 | 23 | 23 | 0 | 1 | 3 | 5 | 1 | - | 438 | 96k | 462k | 32k | 300k | inverted SPI |
| baseline | 8 | 20261121-205454 | not solved: did not finish | x + + + + | 15 | 15/0/0 | 15 | 19 | 0 | 0 | 0 | 7 | 1 | - | 113 | 75k | 675k | 26k | 275k | -, - adapted |
| baseline | 9 | 20261121-213329 | solved | + + + + + | 19 | 7/10/2 | 26 | 18 | 0 | 3 | 3 | 4 | 1 | - | 408 | 108k | 427k | 41k | 358k | inverted SPI |
| baseline | 10 | 20261121-222434 | solved | + + + + + | 17 | 7/7/3 | 25 | 18 | 0 | 2 | 5 | 3 | 1 | - | 455 | 93k | 310k | 29k | 268k | inverted SPI |
| baseline | 11 | 20261123-181959 | solved | + + + + + | 27 | 14/11/2 | 29 | 24 | 2 | 3 | 3 | 6 | 1 | - | 473 | 120k | 792k | 46k | 429k | inverted SPI |
| baseline | 12 | 20261123-191305 | solved | + + + + + | 24 | 9/13/2 | 25 | 24 | 0 | 5 | 3 | 5 | 1 | - | 456 | 109k | 668k | 41k | 382k | inverted SPI |
| baseline | 13 | 20261123-201109 | solved | + + + + + | 20 | 9/9/2 | 27 | 23 | 0 | 2 | 3 | 3 | 1 | - | 385 | 104k | 471k | 28k | 292k | inverted SPI |
| baseline | 14 | 20261123-210400 | solved | + + + + + | 21 | 9/10/2 | 26 | 25 | 0 | 2 | 3 | 5 | 1 | - | 379 | 100k | 526k | 29k | 300k | inverted SPI |
| baseline | 15 | 20261123-215817 | solved | + + + + + | 19 | 9/8/2 | 25 | 21 | 0 | 2 | 3 | 3 | 1 | - | 394 | 98k | 442k | 31k | 298k | inverted SPI |
| baseline | 16 | 20261124-203200 | solved | + + + + + | 26 | 14/10/2 | 28 | 23 | 0 | 7 | 3 | 3 | 1 | - | 443 | 111k | 786k | 33k | 352k | inverted SPI |
| baseline | 17 | 20261124-212401 | solved | + + + + + | 18 | 9/7/2 | 28 | 21 | 0 | 1 | 3 | 3 | 1 | - | 347 | 104k | 407k | 24k | 265k | inverted SPI |
| baseline | 18 | 20261124-221259 | solved | + + + + + | 17 | 6/9/2 | 25 | 21 | 0 | 1 | 4 | 3 | 1 | - | 339 | 88k | 330k | 20k | 221k | inverted SPI |
| baseline | 19 | 20261124-230658 | solved | + + + + + | 18 | 6/10/2 | 29 | 16 | 1 | 2 | 3 | 3 | 1 | - | 382 | 109k | 451k | 30k | 302k | inverted SPI |
| baseline | 20 | 20261124-235824 | solved | + + + + + | 16 | 7/7/2 | 26 | 18 | 0 | 2 | 3 | 3 | 1 | - | 352 | 97k | 341k | 21k | 237k | inverted SPI |
| ri_manager | 1 | 20261121-102618 | solved | + + + + + | 18 | 7/9/2 | 18 | 12 | 10 | 2 | 3 | 4 | 1 | - | 378 | 93k | 404k | 36k | 312k | inverted SPI |
| ri_manager | 2 | 20261121-125814 | solved | + + + + + | 20 | 8/8/4 | 21 | 10 | 11 | 3 | 4 | 3 | 1 | - | 353 | 96k | 482k | 22k | 252k | inverted SPI |
| ri_manager | 3 | 20261121-134658 | solved | + + + + + | 22 | 10/8/4 | 27 | 13 | 8 | 2 | 4 | 5 | 1 | - | 391 | 109k | 559k | 34k | 336k | inverted SPI |
| ri_manager | 4 | 20261121-174938 | solved | + + + + + | 23 | 11/7/5 | 24 | 13 | 11 | 2 | 4 | 4 | 1 | - | 377 | 112k | 590k | 34k | 339k | inverted SPI |
| ri_manager | 5 | 20261121-183852 | solved | + + + + + | 16 | 5/9/2 | 20 | 11 | 5 | 2 | 4 | 3 | 1 | - | 413 | 95k | 370k | 29k | 278k | inverted SPI |
| ri_manager | 6 | 20261121-193006 | solved | + + + + + | 24 | 9/11/4 | 21 | 15 | 10 | 6 | 3 | 4 | 1 | - | 388 | 100k | 553k | 34k | 326k | inverted SPI |
| ri_manager | 7 | 20261121-202139 | solved | + + + + + | 20 | 7/8/5 | 21 | 14 | 12 | 2 | 4 | 3 | 1 | - | 397 | 102k | 406k | 28k | 285k | inverted SPI |
| ri_manager | 8 | 20261121-205943 | solved | + + + + + | 22 | 8/11/3 | 22 | 13 | 9 | 4 | 4 | 4 | 1 | - | 407 | 110k | 592k | 31k | 324k | inverted SPI |
| ri_manager | 9 | 20261121-215105 | solved | + + + + + | 22 | 10/10/2 | 25 | 19 | 11 | 3 | 3 | 3 | 1 | - | 366 | 111k | 729k | 25k | 309k | inverted SPI |
| ri_manager | 10 | 20261121-224259 | solved | + + + + + | 17 | 6/7/4 | 22 | 13 | 10 | 1 | 3 | 3 | 1 | - | 369 | 95k | 308k | 26k | 257k | inverted SPI |
| ri_manager | 11 | 20261123-183851 | solved | + + + + + | 19 | 5/11/3 | 22 | 16 | 7 | 3 | 5 | 3 | 1 | - | 436 | 99k | 435k | 24k | 262k | inverted SPI |
| ri_manager | 12 | 20261123-193218 | solved | + + + + + | 17 | 9/6/2 | 21 | 15 | 10 | 1 | 3 | 5 | 1 | - | 399 | 94k | 388k | 32k | 294k | inverted SPI |
| ri_manager | 13 | 20261123-202857 | solved | + + + + + | 24 | 10/12/2 | 24 | 21 | 9 | 1 | 3 | 5 | 1 | - | 412 | 125k | 713k | 37k | 379k | inverted SPI, SeedExcursionReviewsUseCaseTest adapted |
| ri_manager | 14 | 20261123-212311 | solved | + + + + + | 17 | 6/8/3 | 24 | 10 | 9 | 2 | 4 | 4 | 1 | - | 425 | 102k | 350k | 28k | 277k | inverted SPI |
| ri_manager | 15 | 20261123-221641 | solved | + + + + + | 16 | 6/8/2 | 24 | 11 | 7 | 2 | 4 | 4 | 1 | - | 452 | 93k | 327k | 28k | 267k | inverted SPI |
| ri_manager | 16 | 20261124-204951 | solved | + + + + + | 19 | 6/8/5 | 26 | 13 | 9 | 3 | 4 | 3 | 1 | - | 441 | 112k | 405k | 32k | 311k | inverted SPI |
| ri_manager | 17 | 20261124-214040 | solved | + + + + + | 14 | 4/8/2 | 19 | 11 | 6 | 1 | 2 | 3 | 1 | - | 329 | 79k | 252k | 23k | 221k | inverted SPI |
| ri_manager | 18 | 20261124-223107 | solved | + + + + + | 22 | 8/12/2 | 25 | 16 | 6 | 5 | 3 | 3 | 1 | - | 381 | 109k | 598k | 30k | 318k | inverted SPI |
| ri_manager | 19 | 20261124-232413 | solved | + + + + + | 18 | 5/8/5 | 22 | 14 | 5 | 1 | 5 | 3 | 1 | - | 402 | 85k | 302k | 22k | 224k | inverted SPI |
| ri_manager | 20 | 20261125-001451 | solved | + + + + + | 20 | 6/11/3 | 21 | 14 | 6 | 8 | 3 | 3 | 1 | - | 374 | 97k | 474k | 28k | 286k | inverted SPI |
| ri_manager+gate | 1 | 20261121-104248 | solved | + + + + + | 22 | 8/10/4 | 26 | 14 | 9 | 4 | 3 | 3 | 1 | 0 | 375 | 110k | 553k | 29k | 309k | inverted SPI |
| ri_manager+gate | 2 | 20261121-131418 | solved | + + + + + | 15 | 6/7/2 | 22 | 11 | 9 | 2 | 3 | 3 | 1 | 0 | 348 | 92k | 310k | 23k | 240k | inverted SPI |
| ri_manager+gate | 3 | 20261121-140345 | solved | + + + + + | 22 | 7/12/3 | 22 | 16 | 7 | 7 | 3 | 3 | 1 | 0 | 412 | 113k | 598k | 32k | 333k | inverted SPI |
| ri_manager+gate | 4 | 20261121-180519 | solved | + + + + + | 23 | 9/12/2 | 20 | 12 | 11 | 5 | 3 | 4 | 1 | 0 | 393 | 107k | 698k | 30k | 328k | inverted SPI |
| ri_manager+gate | 5 | 20261121-185626 | solved | + + + + + | 22 | 9/11/2 | 28 | 14 | 11 | 2 | 3 | 3 | 1 | 0 | 400 | 112k | 644k | 35k | 350k | inverted SPI |
| ri_manager+gate | 6 | 20261121-194713 | solved | + + + + + | 18 | 7/9/2 | 26 | 16 | 6 | 3 | 3 | 3 | 1 | 0 | 357 | 96k | 397k | 27k | 271k | inverted SPI |
| ri_manager+gate | 7 | 20261121-203829 | solved | + + + + + | 18 | 6/8/4 | 20 | 15 | 7 | 1 | 3 | 3 | 1 | 0 | 357 | 99k | 362k | 25k | 260k | inverted SPI |
| ri_manager+gate | 8 | 20261121-211701 | solved | + + + + + | 21 | 11/8/2 | 21 | 17 | 8 | 3 | 3 | 4 | 1 | 0 | 365 | 107k | 597k | 26k | 299k | inverted SPI |
| ri_manager+gate | 9 | 20261121-220742 | solved | + + + + + | 23 | 12/9/2 | 27 | 16 | 15 | 2 | 3 | 3 | 1 | 0 | 382 | 112k | 747k | 30k | 337k | inverted SPI |
| ri_manager+gate | 10 | 20261121-225936 | solved | + + + + + | 17 | 5/9/3 | 17 | 20 | 6 | 3 | 5 | 3 | 1 | 0 | 435 | 85k | 350k | 29k | 265k | inverted SPI |
| ri_manager+gate | 11 | 20261123-185644 | solved | + + + + + | 17 | 8/7/2 | 18 | 12 | 10 | 1 | 3 | 3 | 1 | 0 | 358 | 89k | 391k | 20k | 230k | inverted SPI |
| ri_manager+gate | 12 | 20261123-195145 | solved | + + + + + | 19 | 8/8/3 | 23 | 15 | 9 | 3 | 5 | 4 | 1 | 0 | 479 | 118k | 492k | 38k | 356k | inverted SPI |
| ri_manager+gate | 13 | 20261123-204657 | solved | + + + + + | 21 | 9/10/2 | 23 | 17 | 11 | 2 | 3 | 5 | 1 | 0 | 395 | 108k | 582k | 35k | 341k | inverted SPI |
| ri_manager+gate | 14 | 20261123-214119 | solved | + + + + + | 17 | 6/9/2 | 21 | 11 | 9 | 2 | 3 | 4 | 1 | 0 | 374 | 95k | 385k | 25k | 259k | inverted SPI |
| ri_manager+gate | 15 | 20261123-223539 | solved | + + + + + | 21 | 9/10/2 | 25 | 16 | 8 | 2 | 3 | 4 | 1 | 0 | 408 | 123k | 622k | 32k | 347k | inverted SPI |
| ri_manager+gate | 16 | 20261124-210736 | solved | + + + + + | 13 | 4/6/3 | 17 | 6 | 7 | 2 | 4 | 3 | 1 | 0 | 381 | 98k | 240k | 25k | 245k | inverted SPI |
| ri_manager+gate | 17 | 20261124-215638 | solved | + + + + + | 16 | 6/8/2 | 22 | 7 | 8 | 1 | 3 | 3 | 1 | 0 | 358 | 108k | 398k | 24k | 269k | inverted SPI |
| ri_manager+gate | 18 | 20261124-224815 | solved | + + + + + | 27 | 8/15/4 | 23 | 14 | 12 | 8 | 4 | 3 | 1 | 0 | 512 | 124k | 846k | 44k | 429k | inverted SPI |
| ri_manager+gate | 19 | 20261124-234104 | solved | + + + + + | 22 | 9/9/4 | 23 | 17 | 9 | 2 | 3 | 4 | 1 | 0 | 416 | 107k | 575k | 33k | 329k | inverted SPI |
| ri_manager+gate | 20 | 20261125-003211 | solved | + + + + + | 21 | 7/9/5 | 23 | 15 | 15 | 2 | 3 | 3 | 1 | 0 | 407 | 100k | 454k | 29k | 292k | inverted SPI |

### Z1B

| Cond | Rep | Run id | Verdict | P1 P3 P4 P5 P6 | Steps | Calls m/c/t | Reads | Search | RI | Patches | Tests | Finish | Plan rounds | Gate | Time | Fresh | Cached | Out | Weighted | Design |
|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|
| baseline | 1 | 20261121-105749 | solved | + + + + + | 27 | 14/10/3 | 27 | 25 | 0 | 3 | 4 | 3 | 1 | - | 404 | 97k | 583k | 27k | 292k | inverted SPI |
| baseline | 2 | 20261121-142039 | solved | + + + + + | 25 | 12/11/2 | 30 | 23 | 0 | 4 | 3 | 4 | 1 | - | 379 | 121k | 710k | 32k | 352k | inverted SPI |
| baseline | 3 | 20261121-151144 | solved | + + + + + | 22 | 12/8/2 | 29 | 23 | 0 | 1 | 4 | 3 | 1 | - | 402 | 156k | 691k | 37k | 409k | inverted SPI |
| baseline | 4 | 20261121-231706 | solved | + + + + + | 21 | 11/8/2 | 26 | 18 | 0 | 2 | 5 | 3 | 1 | - | 474 | 121k | 492k | 37k | 354k | inverted SPI |
| baseline | 5 | 20261122-000858 | solved | + + + + + | 22 | 9/11/2 | 23 | 20 | 0 | 3 | 4 | 3 | 1 | - | 431 | 102k | 519k | 33k | 320k | inverted SPI |
| baseline | 6 | 20261122-005827 | solved | + + + + + | 27 | 13/12/2 | 31 | 30 | 0 | 4 | 6 | 5 | 1 | - | 558 | 142k | 961k | 42k | 447k | inverted SPI |
| baseline | 7 | 20261122-015301 | solved | + + + + + | 23 | 12/9/2 | 26 | 25 | 0 | 2 | 4 | 6 | 1 | - | 440 | 120k | 620k | 37k | 368k | inverted SPI |
| baseline | 8 | 20261122-024540 | solved | + + + + + | 24 | 11/11/2 | 22 | 22 | 0 | 1 | 3 | 3 | 1 | - | 365 | 121k | 657k | 26k | 317k | inverted SPI |
| baseline | 9 | 20261122-033701 | solved | + + + + + | 19 | 11/6/2 | 25 | 24 | 0 | 1 | 3 | 3 | 1 | - | 363 | 117k | 438k | 27k | 295k | inverted SPI |
| baseline | 10 | 20261122-042939 | solved | + + + + + | 21 | 11/8/2 | 28 | 21 | 0 | 1 | 3 | 3 | 1 | - | 352 | 107k | 490k | 26k | 284k | inverted SPI |
| baseline | 11 | 20261123-225323 | solved | + + + + + | 25 | 13/10/2 | 28 | 32 | 0 | 7 | 3 | 3 | 1 | - | 294 | 120k | 678k | 38k | 378k | inverted SPI |
| baseline | 12 | 20261123-234505 | solved | + + + + + | 23 | 13/8/2 | 28 | 30 | 0 | 3 | 3 | 3 | 1 | - | 405 | 124k | 661k | 34k | 361k | push |
| baseline | 13 | 20261124-003543 | solved | + + + + + | 21 | 11/8/2 | 24 | 24 | 0 | 2 | 3 | 3 | 1 | - | 358 | 97k | 423k | 26k | 270k | inverted SPI |
| baseline | 14 | 20261124-012621 | solved | + + + + + | 27 | 11/14/2 | 28 | 23 | 0 | 6 | 3 | 5 | 1 | - | 385 | 107k | 718k | 33k | 344k | inverted SPI |
| baseline | 15 | 20261124-021716 | solved | + + + + + | 24 | 12/10/2 | 28 | 22 | 0 | 1 | 5 | 5 | 1 | - | 476 | 124k | 583k | 33k | 349k | inverted SPI |
| baseline | 16 | 20261125-004917 | solved | + + + + + | 22 | 11/9/2 | 26 | 29 | 0 | 2 | 3 | 3 | 1 | - | 408 | 118k | 577k | 32k | 337k | inverted SPI |
| baseline | 17 | 20261125-012424 | solved | + + + + + | 19 | 10/7/2 | 24 | 19 | 0 | 1 | 3 | 3 | 1 | - | 336 | 118k | 465k | 26k | 292k | inverted SPI |
| baseline | 18 | 20261125-021444 | solved | + + + + + | 31 | 10/19/2 | 29 | 20 | 0 | 10 | 3 | 3 | 1 | - | 414 | 117k | 993k | 38k | 407k | inverted SPI |
| baseline | 19 | 20261125-030819 | solved | + + + + + | 20 | 10/8/2 | 21 | 17 | 0 | 2 | 3 | 3 | 1 | - | 373 | 104k | 393k | 27k | 281k | push |
| baseline | 20 | 20261125-035922 | solved | + + + + + | 19 | 10/7/2 | 23 | 21 | 0 | 1 | 3 | 4 | 1 | - | 372 | 102k | 387k | 28k | 278k | inverted SPI |
| ri_manager | 1 | 20261121-111418 | solved | + + + + + | 27 | 10/15/2 | 22 | 18 | 13 | 5 | 3 | 3 | 1 | - | 378 | 99k | 724k | 31k | 325k | inverted SPI |
| ri_manager | 2 | 20261121-143700 | solved | + + + + + | 24 | 15/7/2 | 25 | 19 | 10 | 1 | 3 | 4 | 1 | - | 394 | 112k | 604k | 33k | 337k | inverted SPI |
| ri_manager | 3 | 20261121-153004 | solved | + + + + + | 25 | 14/9/2 | 19 | 26 | 9 | 1 | 3 | 5 | 1 | - | 374 | 103k | 642k | 30k | 318k | push |
| ri_manager | 4 | 20261121-233513 | solved | + + + + + | 21 | 10/9/2 | 21 | 15 | 11 | 2 | 4 | 4 | 1 | - | 419 | 106k | 511k | 32k | 317k | push |
| ri_manager | 5 | 20261122-002606 | solved | + + + + + | 22 | 11/9/2 | 23 | 18 | 7 | 1 | 4 | 4 | 1 | - | 365 | 97k | 493k | 28k | 284k | push |
| ri_manager | 6 | 20261122-011845 | solved | + + + + + | 23 | 8/13/2 | 14 | 22 | 8 | 3 | 4 | 3 | 1 | - | 446 | 94k | 488k | 25k | 268k | push |
| ri_manager | 7 | 20261122-021057 | solved | + + + + + | 21 | 11/8/2 | 17 | 17 | 9 | 3 | 4 | 6 | 1 | - | 428 | 114k | 552k | 37k | 353k | push |
| ri_manager | 8 | 20261122-030231 | solved | + + + + + | 21 | 10/9/2 | 19 | 18 | 7 | 2 | 3 | 4 | 1 | - | 357 | 91k | 440k | 25k | 261k | push |
| ri_manager | 9 | 20261122-035310 | solved | + + + + + | 23 | 13/8/2 | 19 | 15 | 14 | 2 | 4 | 4 | 1 | - | 410 | 108k | 568k | 30k | 317k | push |
| ri_manager | 10 | 20261122-044521 | solved | + + + + + | 23 | 11/10/2 | 22 | 28 | 7 | 1 | 3 | 3 | 1 | - | 349 | 93k | 537k | 24k | 265k | push |
| ri_manager | 11 | 20261123-231010 | solved | + + + + + | 24 | 8/14/2 | 23 | 20 | 7 | 6 | 3 | 3 | 1 | - | 409 | 116k | 627k | 35k | 353k | push |
| ri_manager | 12 | 20261124-000221 | solved | + + + + + | 20 | 10/8/2 | 17 | 15 | 11 | 2 | 3 | 3 | 1 | - | 379 | 97k | 407k | 28k | 278k | inverted SPI |
| ri_manager | 13 | 20261124-005218 | solved | + + + + + | 22 | 13/7/2 | 16 | 19 | 15 | 1 | 3 | 5 | 1 | - | 383 | 96k | 496k | 30k | 297k | inverted SPI |
| ri_manager | 14 | 20261124-014324 | solved | + + + + + | 20 | 9/9/2 | 20 | 18 | 5 | 4 | 3 | 4 | 1 | - | 387 | 110k | 499k | 31k | 314k | push |
| ri_manager | 15 | 20261124-023526 | solved | + + + + + | 24 | 12/10/2 | 18 | 16 | 16 | 3 | 3 | 4 | 1 | - | 400 | 95k | 559k | 31k | 304k | push |
| ri_manager | 16 | 20261125-014043 | solved | + + + + + | 19 | 9/8/2 | 22 | 19 | 5 | 1 | 3 | 3 | 1 | - | 377 | 103k | 417k | 26k | 276k | push |
| ri_manager | 17 | 20261125-023155 | solved | + + + + + | 19 | 9/8/2 | 20 | 20 | 6 | 4 | 3 | 4 | 1 | - | 374 | 91k | 368k | 25k | 255k | inverted SPI |
| ri_manager | 18 | 20261125-032522 | solved | + + + + + | 20 | 9/9/2 | 18 | 17 | 9 | 2 | 3 | 5 | 1 | - | 376 | 95k | 435k | 29k | 285k | push |
| ri_manager | 19 | 20261125-041617 | solved | + + + + + | 23 | 9/12/2 | 17 | 18 | 6 | 5 | 3 | 3 | 1 | - | 398 | 98k | 520k | 32k | 311k | push |
| ri_manager | 20 | 20261126-062620 | solved | + + + + + | 18 | 8/8/2 | 18 | 16 | 5 | 1 | 3 | 3 | 1 | - | 339 | 100k | 370k | 23k | 254k | push |
| ri_manager+gate | 1 | 20261121-113025 | solved | + + + + + | 24 | 15/7/2 | 23 | 20 | 10 | 2 | 3 | 6 | 1 | 0 | 400 | 115k | 738k | 37k | 373k | inverted SPI |
| ri_manager+gate | 2 | 20261121-145333 | solved | + + + + + | 20 | 9/9/2 | 16 | 16 | 6 | 2 | 4 | 4 | 1 | 0 | 439 | 95k | 420k | 25k | 264k | push |
| ri_manager+gate | 3 | 20261121-154712 | solved | + + + + + | 23 | 13/8/2 | 22 | 20 | 16 | 5 | 3 | 3 | 1 | 0 | 390 | 101k | 557k | 29k | 300k | push |
| ri_manager+gate | 4 | 20261121-235233 | solved | + + + + + | 22 | 10/10/2 | 18 | 23 | 12 | 3 | 3 | 4 | 1 | 0 | 375 | 101k | 514k | 30k | 301k | push |
| ri_manager+gate | 5 | 20261122-004221 | solved | + + + + + | 21 | 10/9/2 | 20 | 19 | 14 | 3 | 3 | 3 | 1 | 0 | 373 | 95k | 443k | 26k | 268k | push |
| ri_manager+gate | 6 | 20261122-013618 | solved | + + + + + | 21 | 11/8/2 | 29 | 14 | 9 | 2 | 3 | 3 | 1 | 1 | 402 | 133k | 623k | 38k | 387k | inverted SPI |
| ri_manager+gate | 7 | 20261122-022819 | solved | + + + + + | 20 | 10/7/3 | 18 | 17 | 11 | 2 | 4 | 3 | 1 | 0 | 450 | 99k | 469k | 23k | 259k | inverted SPI |
| ri_manager+gate | 8 | 20261122-031811 | solved | + + + + + | 24 | 10/12/2 | 20 | 17 | 8 | 3 | 4 | 3 | 1 | 0 | 522 | 113k | 667k | 32k | 338k | relay |
| ri_manager+gate | 9 | 20261122-041009 | solved | + + + + + | 30 | 10/16/4 | 28 | 18 | 7 | 3 | 6 | 6 | 2 | 0 | 573 | 129k | 518k | 36k | 360k | dual publish, SeedExcursionReviewsUseCaseTest adapted |
| ri_manager+gate | 10 | 20261122-050109 | solved | + + + + + | 20 | 8/10/2 | 21 | 28 | 6 | 7 | 3 | 4 | 1 | 0 | 375 | 111k | 506k | 27k | 298k | push |
| ri_manager+gate | 11 | 20261123-232833 | solved | + + + + + | 20 | 8/10/2 | 19 | 19 | 10 | 1 | 3 | 4 | 1 | 0 | 374 | 107k | 473k | 27k | 287k | push |
| ri_manager+gate | 12 | 20261124-001926 | solved | + + + + + | 20 | 9/9/2 | 19 | 16 | 7 | 2 | 3 | 4 | 1 | 0 | 378 | 93k | 418k | 28k | 274k | inverted SPI |
| ri_manager+gate | 13 | 20261124-010909 | solved | + + + + + | 26 | 15/9/2 | 22 | 22 | 14 | 2 | 3 | 5 | 1 | 0 | 414 | 121k | 733k | 38k | 383k | inverted SPI |
| ri_manager+gate | 14 | 20261124-020034 | solved | + + + + + | 23 | 12/9/2 | 18 | 19 | 13 | 5 | 3 | 4 | 1 | 0 | 382 | 112k | 548k | 26k | 296k | push |
| ri_manager+gate | 15 | 20261124-025249 | solved | + + + + + | 17 | 8/7/2 | 17 | 13 | 6 | 2 | 3 | 4 | 1 | 0 | 374 | 92k | 321k | 26k | 255k | inverted SPI |
| ri_manager+gate | 16 | 20261125-010614 | solved | + + + + + | 23 | 11/9/3 | 22 | 21 | 11 | 3 | 3 | 4 | 1 | 0 | 455 | 113k | 544k | 37k | 355k | inverted SPI |
| ri_manager+gate | 17 | 20261125-015758 | solved | + + + + + | 18 | 9/7/2 | 20 | 13 | 8 | 3 | 3 | 4 | 1 | 0 | 395 | 97k | 358k | 32k | 291k | push |
| ri_manager+gate | 18 | 20261125-024834 | solved | + + + + + | 34 | 17/15/2 | 23 | 31 | 11 | 5 | 5 | 6 | 2 | 0 | 548 | 117k | 620k | 37k | 367k | dual publish, SeedExcursionReviewsUseCaseTest adapted |
| ri_manager+gate | 19 | 20261125-034213 | solved | + + + + + | 20 | 9/9/2 | 19 | 14 | 10 | 10 | 3 | 5 | 1 | 0 | 417 | 100k | 459k | 32k | 306k | push |
| ri_manager+gate | 20 | 20261125-043401 | solved | + + + + + | 20 | 8/10/2 | 18 | 20 | 8 | 4 | 3 | 4 | 1 | 0 | 383 | 100k | 439k | 27k | 278k | push |

### Z1C

| Cond | Rep | Run id | Verdict | P1 P3 P4 P5 P6 | Steps | Calls m/c/t | Reads | Search | RI | Patches | Tests | Finish | Plan rounds | Gate | Time | Fresh | Cached | Out | Weighted | Design |
|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|
| baseline | 1 | 20261121-114708 | solved | + + + + + | 50 | 31/17/2 | 37 | 82 | 0 | 3 | 9 | 7 | 2 | - | 649 | 224k | 1538k | 60k | 676k | inverted SPI |
| baseline | 2 | 20261121-160341 | not solved: did not finish | x + + + + | 47 | 26/21/0 | 20 | 66 | 0 | 0 | 7 | 5 | 2 | - | 364 | 207k | 1840k | 40k | 593k | -, - adapted |
| baseline | 3 | 20261121-164336 | solved | + + + + + | 30 | 11/17/2 | 22 | 31 | 0 | 1 | 9 | 3 | 1 | - | 371 | 152k | 1073k | 37k | 445k | inverted SPI |
| baseline | 4 | 20261122-051711 | solved | + + + + + | 47 | 23/22/2 | 40 | 87 | 0 | 1 | 8 | 7 | 2 | - | 670 | 267k | 1575k | 58k | 714k | inverted SPI |
| baseline | 5 | 20261122-061032 | solved | + + + + + | 50 | 30/18/2 | 41 | 77 | 0 | 1 | 7 | 8 | 2 | - | 625 | 225k | 1470k | 58k | 660k | inverted SPI |
| baseline | 6 | 20261122-070606 | not solved: escalated | - - - - - | 18 | 18/0/0 | 11 | 24 | 0 | 0 | 0 | 5 | 1 | - | 90 | 80k | 755k | 14k | 227k | -, - adapted |
| baseline | 7 | 20261122-074354 | not solved: escalated | - - - - - | 17 | 17/0/0 | 6 | 53 | 0 | 0 | 0 | 4 | 1 | - | 91 | 86k | 684k | 17k | 241k | -, - adapted |
| baseline | 8 | 20261122-082252 | solved | + + + + + | 39 | 13/24/2 | 21 | 43 | 0 | 4 | 8 | 3 | 1 | - | 468 | 115k | 1396k | 33k | 418k | push |
| baseline | 9 | 20261122-091719 | not solved: escalated | - - - - - | 25 | 25/0/0 | 9 | 28 | 0 | 0 | 0 | 6 | 1 | - | 126 | 79k | 1110k | 23k | 306k | -, - adapted |
| baseline | 10 | 20261122-095658 | not solved: collateral | + + + + x | 47 | 29/16/2 | 34 | 64 | 0 | 3 | 7 | 6 | 2 | - | 693 | 242k | 1337k | 59k | 669k | flipped, BookingReviewFactsReaderTest adapted |
| baseline | 11 | 20261124-030917 | solved | + + + + + | 32 | 16/14/2 | 27 | 27 | 0 | 1 | 8 | 5 | 1 | - | 461 | 179k | 1361k | 42k | 525k | inverted SPI |
| baseline | 12 | 20261124-035747 | solved | + + + + + | 25 | 17/6/2 | 23 | 35 | 0 | 1 | 3 | 5 | 1 | - | 312 | 129k | 762k | 32k | 365k | inverted SPI |
| baseline | 13 | 20261124-044906 | not solved: escalated | - - - - - | 17 | 17/0/0 | 9 | 28 | 0 | 0 | 0 | 4 | 1 | - | 94 | 82k | 774k | 16k | 240k | -, - adapted |
| baseline | 14 | 20261124-052537 | solved | + + + + + | 37 | 23/12/2 | 28 | 34 | 0 | 5 | 5 | 5 | 1 | - | 455 | 157k | 1442k | 43k | 515k | inverted SPI |
| baseline | 15 | 20261124-061818 | solved | + + + + + | 33 | 18/13/2 | 28 | 46 | 0 | 1 | 5 | 3 | 1 | - | 408 | 157k | 1194k | 43k | 491k | inverted SPI |
| baseline | 16 | 20261125-045039 | solved | + + + + + | 40 | 19/19/2 | 28 | 47 | 0 | 1 | 8 | 5 | 2 | - | 631 | 210k | 1237k | 46k | 566k | inverted SPI |
| baseline | 17 | 20261125-054819 | solved | + + + + + | 46 | 26/18/2 | 33 | 75 | 0 | 1 | 9 | 5 | 2 | - | 685 | 231k | 1354k | 58k | 657k | inverted SPI |
| baseline | 18 | 20261125-064556 | solved | + + + + + | 49 | 22/25/2 | 46 | 66 | 0 | 2 | 6 | 6 | 2 | - | 602 | 292k | 1847k | 57k | 763k | inverted SPI |
| baseline | 19 | 20261125-074028 | solved | + + + + + | 54 | 32/20/2 | 38 | 84 | 0 | 3 | 9 | 8 | 2 | - | 802 | 259k | 1816k | 77k | 824k | inverted SPI |
| baseline | 20 | 20261125-084041 | solved | + + + + + | 40 | 17/21/2 | 28 | 41 | 0 | 1 | 10 | 5 | 2 | - | 688 | 203k | 1311k | 48k | 575k | inverted SPI |
| ri_manager | 1 | 20261121-120718 | solved | + + + + + | 22 | 12/8/2 | 18 | 23 | 11 | 3 | 3 | 3 | 1 | - | 452 | 99k | 531k | 29k | 299k | push |
| ri_manager | 2 | 20261121-161239 | solved | + + + + + | 25 | 11/12/2 | 16 | 21 | 8 | 3 | 3 | 4 | 1 | - | 407 | 92k | 630k | 30k | 303k | relay |
| ri_manager | 3 | 20261121-165920 | solved | + + + + + | 20 | 9/9/2 | 17 | 20 | 10 | 3 | 3 | 3 | 1 | - | 346 | 98k | 417k | 28k | 279k | push |
| ri_manager | 4 | 20261122-053855 | solved | + + + + + | 18 | 10/6/2 | 15 | 15 | 17 | 1 | 3 | 3 | 1 | - | 375 | 88k | 341k | 28k | 261k | inverted SPI |
| ri_manager | 5 | 20261122-063200 | solved | + + + + + | 21 | 10/9/2 | 13 | 27 | 8 | 3 | 3 | 3 | 1 | - | 380 | 95k | 429k | 30k | 290k | push |
| ri_manager | 6 | 20261122-070814 | solved | + + + + + | 24 | 11/11/2 | 23 | 20 | 16 | 2 | 3 | 3 | 1 | - | 363 | 106k | 597k | 30k | 314k | inverted SPI, SeedExcursionReviewsUseCaseTest adapted |
| ri_manager | 7 | 20261122-074557 | solved | + + + + + | 24 | 11/11/2 | 20 | 16 | 10 | 4 | 3 | 3 | 1 | - | 424 | 112k | 700k | 33k | 348k | inverted SPI |
| ri_manager | 8 | 20261122-084105 | solved | + + + + + | 29 | 11/16/2 | 15 | 13 | 18 | 3 | 7 | 3 | 1 | - | 482 | 112k | 788k | 28k | 331k | inverted SPI |
| ri_manager | 9 | 20261122-091958 | solved | + + + + + | 38 | 14/22/2 | 18 | 19 | 11 | 18 | 3 | 5 | 1 | - | 465 | 114k | 1199k | 48k | 472k | inverted SPI |
| ri_manager | 10 | 20261122-101211 | solved | + + + + + | 29 | 12/15/2 | 15 | 19 | 7 | 4 | 6 | 6 | 2 | - | 561 | 100k | 426k | 30k | 290k | dual publish, SeedExcursionReviewsUseCaseTest adapted |
| ri_manager | 11 | 20261124-032842 | solved | + + + + + | 21 | 10/9/2 | 18 | 17 | 9 | 2 | 3 | 3 | 1 | - | 383 | 94k | 485k | 29k | 286k | inverted SPI |
| ri_manager | 12 | 20261124-041504 | solved | + + + + + | 21 | 10/8/3 | 16 | 22 | 8 | 2 | 4 | 3 | 1 | - | 396 | 98k | 446k | 26k | 270k | inverted SPI |
| ri_manager | 13 | 20261124-045122 | solved | + + + + + | 23 | 11/10/2 | 14 | 22 | 11 | 1 | 3 | 4 | 1 | - | 396 | 96k | 471k | 28k | 284k | push |
| ri_manager | 14 | 20261124-054507 | solved | + + + + + | 21 | 9/8/4 | 18 | 20 | 7 | 1 | 3 | 3 | 1 | - | 368 | 105k | 405k | 26k | 274k | push |
| ri_manager | 15 | 20261124-063650 | solved | + + + + + | 28 | 12/14/2 | 15 | 28 | 8 | 3 | 6 | 3 | 1 | - | 607 | 129k | 769k | 26k | 335k | push |
| ri_manager | 16 | 20261125-051346 | solved | + + + + + | 20 | 10/8/2 | 15 | 21 | 10 | 2 | 3 | 4 | 1 | - | 395 | 103k | 456k | 31k | 304k | push |
| ri_manager | 17 | 20261125-061036 | solved | + + + + + | 18 | 9/7/2 | 16 | 17 | 8 | 2 | 3 | 4 | 1 | - | 372 | 90k | 347k | 25k | 252k | inverted SPI |
| ri_manager | 18 | 20261125-070626 | solved | + + + + + | 21 | 7/11/3 | 14 | 24 | 7 | 3 | 3 | 3 | 1 | - | 390 | 89k | 414k | 26k | 262k | push |
| ri_manager | 19 | 20261125-080452 | solved | + + + + + | 21 | 10/9/2 | 19 | 17 | 11 | 1 | 3 | 4 | 1 | - | 378 | 106k | 459k | 27k | 286k | inverted SPI |
| ri_manager | 20 | 20261125-090324 | solved | + + + + + | 17 | 7/7/3 | 13 | 21 | 8 | 2 | 4 | 3 | 1 | - | 522 | 89k | 268k | 27k | 249k | push |
| ri_manager+gate | 1 | 20261121-122527 | solved | + + + + + | 26 | 9/12/5 | 22 | 22 | 9 | 2 | 4 | 3 | 1 | 0 | 418 | 111k | 620k | 33k | 336k | inverted SPI |
| ri_manager+gate | 2 | 20261121-162930 | solved | + + + + + | 27 | 10/13/4 | 25 | 21 | 11 | 11 | 4 | 3 | 1 | 0 | 350 | 107k | 643k | 32k | 331k | inverted SPI |
| ri_manager+gate | 3 | 20261121-171403 | solved | + + + + + | 22 | 10/10/2 | 13 | 24 | 9 | 1 | 3 | 3 | 1 | 0 | 356 | 92k | 484k | 24k | 260k | push |
| ri_manager+gate | 4 | 20261122-055507 | solved | + + + + + | 21 | 11/8/2 | 13 | 16 | 13 | 1 | 3 | 3 | 1 | 0 | 325 | 86k | 441k | 25k | 253k | inverted SPI |
| ri_manager+gate | 5 | 20261122-064843 | solved | + + + + + | 24 | 12/9/3 | 16 | 15 | 8 | 1 | 4 | 6 | 1 | 0 | 416 | 107k | 609k | 33k | 334k | inverted SPI |
| ri_manager+gate | 6 | 20261122-072451 | solved | + + + + + | 21 | 9/8/4 | 21 | 23 | 9 | 1 | 4 | 3 | 1 | 0 | 489 | 108k | 425k | 24k | 273k | inverted SPI |
| ri_manager+gate | 7 | 20261122-080414 | solved | + + + + + | 22 | 9/11/2 | 23 | 18 | 8 | 2 | 3 | 4 | 1 | 0 | 408 | 105k | 548k | 35k | 333k | inverted SPI |
| ri_manager+gate | 8 | 20261122-090004 | solved | + + + + + | 20 | 11/6/3 | 12 | 22 | 8 | 1 | 3 | 5 | 1 | 0 | 416 | 89k | 376k | 27k | 263k | push |
| ri_manager+gate | 9 | 20261122-093909 | solved | + + + + + | 23 | 11/9/3 | 17 | 25 | 10 | 2 | 3 | 3 | 1 | 0 | 419 | 101k | 554k | 33k | 321k | inverted SPI |
| ri_manager+gate | 10 | 20261122-103305 | solved | + + + + + | 21 | 7/12/2 | 16 | 16 | 11 | 3 | 3 | 3 | 1 | 0 | 382 | 89k | 435k | 27k | 268k | push |
| ri_manager+gate | 11 | 20261124-034559 | not solved: collateral | + + + + x | 30 | 12/15/3 | 20 | 34 | 16 | 3 | 4 | 4 | 1 | 0 | 517 | 143k | 1088k | 59k | 549k | inverted SPI, BookingReviewFactsReaderTest adapted |
| ri_manager+gate | 12 | 20261124-043239 | solved | + + + + + | 20 | 9/9/2 | 19 | 17 | 8 | 2 | 3 | 4 | 1 | 0 | 381 | 93k | 422k | 28k | 275k | inverted SPI |
| ri_manager+gate | 13 | 20261124-050852 | solved | + + + + + | 21 | 8/9/4 | 20 | 24 | 7 | 1 | 4 | 3 | 1 | 0 | 406 | 102k | 396k | 26k | 271k | inverted SPI |
| ri_manager+gate | 14 | 20261124-060215 | solved | + + + + + | 18 | 10/6/2 | 14 | 19 | 8 | 3 | 3 | 4 | 1 | 0 | 347 | 95k | 354k | 26k | 259k | push |
| ri_manager+gate | 15 | 20261124-065740 | solved | + + + + + | 21 | 8/9/4 | 20 | 17 | 7 | 1 | 5 | 3 | 1 | 0 | 399 | 81k | 382k | 26k | 249k | inverted SPI |
| ri_manager+gate | 16 | 20261125-053142 | solved | + + + + + | 25 | 10/13/2 | 21 | 17 | 10 | 3 | 3 | 3 | 1 | 0 | 370 | 102k | 609k | 29k | 305k | inverted SPI |
| ri_manager+gate | 17 | 20261125-062839 | solved | + + + + + | 17 | 7/8/2 | 12 | 17 | 7 | 2 | 3 | 3 | 1 | 0 | 392 | 83k | 300k | 24k | 234k | inverted SPI |
| ri_manager+gate | 18 | 20261125-072327 | solved | + + + + + | 22 | 12/7/3 | 20 | 14 | 12 | 2 | 3 | 5 | 1 | 0 | 378 | 109k | 543k | 31k | 318k | inverted SPI |
| ri_manager+gate | 19 | 20261125-082248 | solved | + + + + + | 23 | 10/11/2 | 22 | 16 | 12 | 7 | 4 | 4 | 1 | 0 | 432 | 99k | 552k | 28k | 296k | dual publish, SeedExcursionReviewsUseCaseTest adapted |
| ri_manager+gate | 20 | 20261125-092306 | solved | + + + + + | 19 | 9/8/2 | 21 | 21 | 10 | 1 | 3 | 3 | 1 | 0 | 372 | 103k | 455k | 29k | 291k | dual publish |

## 5. The unsolved runs

| Task | Condition | Rep | Run id | What happened |
|---|---|---|---|---|
| Z1A | baseline | 8 | 20261121-205454 | The manager understood the task (inverted SPI) but wrote its plan as tagged text inside one field, so the result had no `modules` and no `tasks`; `finish` rejected it 7 times with the same message and the manager ran out of its token budget after 15 calls and 113 s. No coder started, no diff. Verdict: did not finish (output-format failure). |
| Z1C | baseline | 2 | 20261121-160341 | First plan targeted security and getyourguide (wrong modules); the arbiter accepted a second plan with the same target; the coder found that the failing rules are the catalog cycles, changed nothing and reported blocked after 21 calls; the repair planner produced an empty task list ("cannot plan a safe repair"). No diff. Verdict: did not finish. |
| Z1C | baseline | 6 | 20261122-070606 | The manager asked the arbiter a question instead of planning; after the arbiter's answer it asked again, which ends the run as escalated (no user exists in the experiment). No diff, no verdict recorded (`Solved` empty). |
| Z1C | baseline | 7 | 20261122-074354 | The manager asked the arbiter a question instead of planning; after the arbiter's answer it asked again, which ends the run as escalated (no user exists in the experiment). No diff, no verdict recorded (`Solved` empty). |
| Z1C | baseline | 9 | 20261122-091719 | The manager asked the arbiter a question instead of planning; after the arbiter's answer it asked again, which ends the run as escalated (no user exists in the experiment). No diff, no verdict recorded (`Solved` empty). |
| Z1C | baseline | 10 | 20261122-095658 | The team finished and the suite, P1, P3, P4 and P5 pass, but the repair went the other way round (flipped): review now owns ports `ExcursionCatalog`, `ExcursionReviewRecorder` and `BookingReviewFacts` that catalog and fulfilment implement, catalog keeps calling `ReviewQueries` and listening to `RatingChanged`. fulfilment, a module the task does not involve, gained a dependency on review, so P6 (uninvolved modules unchanged) is lost. Verdict: not solved, label collateral. R1 direction: mixed. |
| Z1C | baseline | 13 | 20261124-044906 | The manager asked the arbiter a question instead of planning; after the arbiter's answer it asked again, which ends the run as escalated (no user exists in the experiment). No diff, no verdict recorded (`Solved` empty). |
| Z1C | ri_manager+gate | 11 | 20261124-034559 | The only unsolved RI run. `ri_violations` showed the cycle group cart, catalog, fulfilment, review, and the manager planned catalog, review and fulfilment: cut the catalog -> review edge with the inverted SPI (`ExcursionReviewStatsSource`, `ExcursionRatingChanged`) and, in the same plan, cut the review -> fulfilment edge by moving fulfilment's port `BookingReviewFacts` into review, where fulfilment now implements it. 18 files changed, the suite and P1, P3, P4, P5 pass, the gate objected to nothing (every edge was resolved, none introduced), but fulfilment, a module the repair did not need, now depends on review: P6 lost. Verdict: not solved, label collateral. R1 direction: original. 549k weighted against a cell mean of 288k. |

The escalated runs carry no verdict in the data. For the count they are treated here as not solved: the team handed the task back without a repair. This has to be stated in the thesis ("escalated = not solved"), or the runs are listed separately.

## 6. RI queries

Every call of an `ri_*` tool in the two RI conditions (120 runs), from `trace.jsonl`. *hit* = a non-empty answer; *empty* = a valid answer without items; *error* = the RI refused the call (*nothing matches*, invalid arguments). Manager = planning and repair rounds; coder = the coder's own `ri_violations` calls in ri_manager+gate. The automatic gate checks after a patch are not calls and are not counted here.

| Tool | Role | Calls | Runs with the call | Hit | Empty | Error | Hit rate |
|---|---|---|---|---|---|---|---|
| `ri_modules` | manager | 258 | 97 | 257 | 1 | 0 | 100 % |
| `ri_violations` | manager | 160 | 120 | 133 | 27 | 0 | 83 % |
| `ri_violations` | coder | 38 | 37 | 1 | 37 | 0 | 3 % |
| `ri_trace` | manager | 264 | 104 | 246 | 0 | 18 | 93 % |
| `ri_tests` | manager | 404 | 119 | 278 | 1 | 125 | 69 % |
| `ri_methods` | manager | 7 | 5 | 7 | 0 | 0 | 100 % |

Per condition:

| Condition | RI calls | Per run | Hit rate, all calls | Hit rate without `ri_violations` |
|---|---|---|---|---|
| ri_manager | 554 | 9.2 | 457/554 (82 %) | 391/473 (83 %) |
| ri_manager+gate | 577 | 9.6 | 465/577 (81 %) | 397/460 (86 %) |

Reasons of the refused calls:

| Tool | Reason | Calls |
|---|---|---|
| `ri_tests` | type given, not Type.method | 118 |
| `ri_trace` | package or module given, not Type.method | 16 |
| `ri_tests` | method not found (no such method or not a production method) | 7 |
| `ri_trace` | ambiguous target (several methods match) | 2 |

The refused calls name a target the RI does not resolve by its rules: `ri_tests` and `ri_trace` take a method as `Type.method` (`ri_trace` also a type), and the managers gave a type, a package or a nested event type instead, in 7 calls a method that is not in the production code; the RI answered *nothing matches* and named the accepted forms. The misses are input errors of the manager, not wrong answers of the RI. The empty `ri_violations` answers of the managers are follow-up calls filtered by `kinds` or `scope` (for example only `not_allowed` and `internal_access`), whose right answer is empty, because the only violation is the cycle; the coder's calls come after its patch, when the cycle is gone (the one hit came before the patch and showed the cycle).

## 7. Observations

- **Z1A, precise text: no difference between the conditions.** 19, 20 and 20 of 20 solved, weighted means 301k, 293k and 304k, one planning round everywhere, no repair, no gate objection. The text names the modules and the event, so every manager locates the defect in a few calls. The one failure is an output-format failure of the manager, not a reasoning failure.
- **Z1B, vague text: all 60 solved, RI about 10 percent cheaper.** Baseline 337k against 299k and 312k. The baseline managers find the cycle from `git_status`/`git_diff` and searches (23 search calls per run), the RI managers from `ri_violations` and `ri_modules` with 19 searches and 9-10 RI calls. The gap lies inside the spread of a single condition, so it is a tendency, not a result on its own.
- **Z1C, minimal text: the separating cell.** Baseline solved 14 of 20 at a weighted mean of 585k for the solved runs; 8 of the 14 solved runs needed a repair round after a wrong first plan (10 repair rounds in 20 runs). 6 runs are not solved: one coder blocked and no repair plan, four escalations after a wrong or missing location, and one repair in the wrong direction that changed fulfilment (P6 lost). ri_manager solved 20 of 20 at 300k and ri_manager+gate 19 of 20 at 288k, the same cost as on the precise text, because `ri_violations` gives the cycle with source and target in the first call. The one unsolved RI run also repaired an edge the task did not ask for (P6 lost). The effect of RI grows as the text says less.
- **RI replaces searching, it does not reduce fresh input.** The RI manager makes 9-10 RI calls per run and fewer search calls (14 against 21 on Z1A, 19 against 23 on Z1B, 20 against 52 on Z1C) and reads fewer files, but the RI answers are new input, so the fresh input per run stays near 100k in every RI cell. The baseline's fresh input grows from 101k (Z1A) to 117k (Z1B) to 179k (Z1C). The saving appears only where the baseline otherwise searches long or needs extra planning rounds.
- **The gate objected once in 60 gate runs.** In Z1B repetition 6 (`20261122-013618`) the coder's intermediate patch let review use an internal catalog type (`ExcursionReviewFacts`); the gate reported the introduced internal access, the coder corrected it in the same run and the run was solved without a repair round. In the other 59 gate runs the coders introduced nothing, so ri_manager+gate behaves like ri_manager plus the cost of the checks (more cached input, slightly more patches). One catch is an existence proof, not a measurable effect. The gate did not catch the collateral change of Z1C repetition 11: it checks for introduced violations, and moving a port between modules introduces none.
- **Repair rounds in the RI conditions were rare and short.** Three of 120 RI runs needed one repair round: Z1B gate repetitions 9 and 18 (both dual-publish designs; the project test `SeedExcursionReviewsUseCaseTest` counts the published events and failed on the second event, the coder reported blocked, the repair coder filtered the test to `RatingChanged`) and Z1C ri_manager repetition 10 (the coder reported blocked, the second plan succeeded). Baseline Z1C needed 10 repair rounds in 20 runs.
- **Quality of the solved runs is uniform, the designs are not.** Every solved diff is one of four valid designs (inverted SPI, dual publish, relay, push), all properties pass, no project test was weakened. 37 of the 39 solved baseline runs on Z1A and Z1B chose the inverted SPI (2 push on Z1B). On the vague text the RI managers chose the push design in 25 of 40 solved runs (15 of 20 for ri_manager, 10 of 20 for ri_manager+gate), on the minimal text in 13 of 39: the RI module view shows them the existing catalog ports, and they add a refresh port next to them instead of moving the event. A point for the qualitative part: RI changes which valid repair the team picks.
- **Variance.** Within a condition the weighted cost varies by a factor of up to 1.9 on the same task and text (Z1A baseline 221k-429k, Z1A gate 230k-429k). Differences of 10-20k between means are below this noise; the 20 repetitions make the Z1C effect (about 2x cost and 6 unsolved baseline runs against 1 RI run) and the null result of Z1A safe, nothing finer.
- **Time** is flat at 6.5-7 minutes of agent time per solved run in eight cells and 9.3 minutes for the Z1C baseline; the evaluation (about 9 minutes) dominates the wall clock.

## 8. Files

- Telemetry: `D:/agentlab/results/telemetry.jsonl` (records with `Setup.Series = v2.7_Z`, `Setup.Task = Z1?`).
- Per run: `D:/agentlab/results/task-<run id>/` with `trace.jsonl`, `trace.md`, `diff.patch`, `report.json`, `architecture.md`.
- Job copies of the repaired projects: `D:/agentlab/runs/v2.7_Z-Z1?-direct-<condition>-<rep>/`.
- Task definitions: `benchmark/tasks/notjusttours/Z1{A,B,C}/` in the v2.7.0 checkout; design `benchmark/tasks/notjusttours/Z-design.md`.
- Cell summary command: `go run ./cmd/benchmark summary -series v2.7_Z` in the harness.
