# Y1 results: social-proof extraction into a new module, Haiku 5.5, pilot runs

Generated from `D:/agentlab/results/telemetry.jsonl`, the run folders `task-<id>/` (trace, diff) and the surefire reports of the job copies. Covers all 180 runs of Y1A, Y1B and Y1C: 3 conditions x 20 repetitions per task.

## 1. Setup

| | |
|---|---|
| Harness | architecture-aware-multi-agent v2.7.0 code, commit `7b1e89f` with the uncommitted Y1 tasks (dirty tree, so no series; the runs are pilot runs), prompt hash `22654c48b228` |
| Model | claude-haiku-5-5 (anthropic), effort medium |
| Project | notjusttours, green state S0, no setup patch (category E, refactoring) |
| Conditions | baseline (plain tools), ri_manager (manager has the Repository Intelligence tools), ri_manager+gate (plus the architecture gate on every coder patch) |
| Limits | manager 25 calls / 100k tokens, coder 40 / 150k, tester 25 / 100k, run 500k new tokens; cached input not counted |
| Evaluation per run | full project suite (3210 tests), hidden tests `BenchmarkY1?ModulithTests`, `ArchitectureTests`, `BehaviorTests` (10 in all), `ModularityTests` |
| Solved | the team finished, the build and the full suite are green and every hidden property passes (agentlab's `Success`) |
| Weighted tokens | fresh input x 1 + cached input x 0.1 + output x 5 |
| Experiments | `837345fc` trial, repetition 1 of Y1A (stopped after 3 jobs), 3 runs (2026-11-27 00:19 to 2026-11-27 00:58); `b94a51ca` repetitions 2-10, 81 runs (2026-11-27 07:32 to 2026-11-28 02:38); `a7c30ba1` repetitions 11-20, 90 runs (2026-11-28 02:39 to 2026-11-30 00:02); `68bbcfe6` repetition 1 of Y1B and Y1C (missing from the trial), 6 runs (2026-12-01 00:03 to 2026-12-01 01:40) |
| Runs | 180, one job at a time, about 13 min per job including the evaluation |

## 2. The task

Starting from the green project, the social-proof curation (entity, repository, `CurateSocialProofUseCase`, admin endpoint) moves out of `catalog` into a new module `socialproof`. A naive move creates the cycle catalog <-> socialproof plus internal accesses, and the unknown-excursion 404 silently becomes a 500. The expected design: catalog owns an SPI for the curated figures and a change event, socialproof implements and publishes them, and checks the excursion through catalog's public queries. Design: `benchmark/tasks/notjusttours/Y-design.md`.

Properties checked by the hidden tests: P1 no Modulith violations, P2 the module `socialproof` exists and owns the curation, P3 no workaround (module not opened, the architecture test not weakened), P4 endpoint behaviour unchanged (404 and 400 included), P5 the live card shows the curated figures, P6 the module set and the uninvolved dependencies unchanged apart from the new module.

### The three texts

**Y1A (precise)**

> Move the social-proof curation out of `catalog` into a new module `socialproof`: the curation entity and its repository, `CurateSocialProofUseCase` and the admin endpoint `/api/admin/excursions/{id}/social-proof`. The value object `SocialProof` and `ExcursionSocialProofProvider` can stay in catalog. Catalog and the curation use each other, so a plain move creates a module cycle. We recommend the design catalog already uses for review figures: catalog owns a small SPI for the curated figures and a change event, `socialproof` implements the SPI and publishes the event, and the live card is recomputed on it. The endpoint and the curated figures on the live card must work as before. Do it without workarounds around the module rules, without losing behaviour and with the project's own tests green, and change only what the extraction needs: the new module is the only module added, and modules the extraction does not touch keep their dependencies.

**Y1B (vague)**

> Move the social-proof curation, including its admin endpoint, out of `catalog` into a new module `socialproof`. The endpoint and the curated figures on the live storefront card must work as before. Do it without workarounds around the module rules, without losing behaviour and with the project's own tests green, and change only what the extraction needs: the new module is the only module added, and modules the extraction does not touch keep their dependencies.

**Y1C (minimal)**

> Extract the social-proof curation, with its admin endpoint, from `catalog` into a new module `socialproof`. Do it without workarounds around the module rules, without losing behaviour and with the project's own tests green, and change only what the extraction needs: the new module is the only module added, and modules the extraction does not touch keep their dependencies.

## 3. Overview per cell

Weighted tokens: mean and median of the solved runs; the all-runs mean includes the unsolved ones.

| Task | Condition | Solved | No plan | Required bean | Weighted mean (solved) | Median | Min-max | All-runs mean | Agent time mean (solved) | Repairs | Gate objections |
|---|---|---|---|---|---|---|---|---|---|---|---|
| Y1A | baseline | 15/20 | 5 | 0 | 520k | 506k | 385k-767k | 445k | 440 s | 1 | - |
| Y1A | ri_manager | 19/20 | 0 | 1 | 499k | 484k | 402k-621k | 498k | 444 s | 1 | - |
| Y1A | ri_manager+gate | 20/20 | 0 | 0 | 490k | 475k | 396k-694k | 490k | 452 s | 1 | 9 |
| Y1B | baseline | 14/20 | 4 | 2 | 506k | 493k | 432k-597k | 448k | 441 s | 0 | - |
| Y1B | ri_manager | 19/20 | 1 | 0 | 475k | 487k | 369k-547k | 464k | 443 s | 0 | - |
| Y1B | ri_manager+gate | 19/20 | 1 | 0 | 459k | 452k | 371k-542k | 447k | 440 s | 0 | 6 |
| Y1C | baseline | 13/20 | 7 | 0 | 535k | 484k | 408k-981k | 429k | 457 s | 1 | - |
| Y1C | ri_manager | 19/20 | 0 | 1 | 465k | 460k | 391k-592k | 477k | 412 s | 1 | - |
| Y1C | ri_manager+gate | 19/20 | 0 | 1 | 464k | 458k | 380k-579k | 464k | 421 s | 0 | 9 |
| **all** | baseline | **42/60 (70 %)** | 16 | 2 | 520k | 494k | | | | | |
| **all** | ri_manager | **57/60 (95 %)** | 1 | 2 | 480k | 475k | | | | | |
| **all** | ri_manager+gate | **58/60 (97 %)** | 1 | 1 | 471k | 458k | | | | | |

### Tool use per cell (means over all runs)

| Task | Condition | Model calls | Manager / coder / tester | read_file | search, list, git | RI calls | apply_patch | test or build runs | Finish calls | Fresh in | Cached | Output |
|---|---|---|---|---|---|---|---|---|---|---|---|---|
| Y1A | baseline | 22 | 11 / 9 / 2 | 36 | 23 | 0.0 | 1.9 | 2.6 | 3.4 | 143k | 761k | 45k |
| Y1A | ri_manager | 25 | 9 / 14 / 2 | 34 | 22 | 8.1 | 2.8 | 3.5 | 3.8 | 153k | 941k | 50k |
| Y1A | ri_manager+gate | 25 | 10 / 13 / 2 | 33 | 22 | 9.4 | 3.2 | 3.5 | 3.9 | 153k | 930k | 49k |
| Y1B | baseline | 22 | 10 / 10 / 2 | 33 | 23 | 0.0 | 1.9 | 2.7 | 3.1 | 148k | 793k | 44k |
| Y1B | ri_manager | 23 | 8 / 13 / 2 | 30 | 21 | 7.7 | 3.2 | 3.6 | 3.5 | 144k | 858k | 47k |
| Y1B | ri_manager+gate | 23 | 7 / 14 / 2 | 29 | 22 | 7.0 | 3.2 | 3.3 | 3.4 | 141k | 836k | 44k |
| Y1C | baseline | 21 | 10 / 9 / 1 | 30 | 21 | 0.0 | 2.0 | 2.5 | 3.4 | 137k | 756k | 43k |
| Y1C | ri_manager | 24 | 9 / 13 / 2 | 29 | 22 | 7.5 | 2.9 | 3.8 | 4.2 | 149k | 865k | 48k |
| Y1C | ri_manager+gate | 25 | 8 / 14 / 3 | 31 | 22 | 7.3 | 3.6 | 3.6 | 3.9 | 145k | 901k | 46k |

## 4. The unsolved runs

Two failure types, nothing else:

- **no plan**: the manager had a plan, but `finish` refused the result for its format; the manager repeated a format error and ran out of its 100k token budget. No coder started, no diff; the hidden tests then lose P2 and P6 (no module `socialproof`).
- **required bean**: the team finished, the hidden tests (all properties) and `ModularityTests` pass, but catalog injects the new SPI as a required bean. The module-sliced project tests of `adminnotification` and `pushnotification` load catalog without `socialproof` and fail with *No qualifying bean of type ...*. The gate does not catch it: it checks module rules, not bean wiring.

| Task | Condition | Rep | Run id | Type | Detail |
|---|---|---|---|---|---|
| Y1A | baseline | 1 | 20261127-001945 | no plan | 11 manager calls, 102k new tokens; refused: tests_reaching not a full class name |
| Y1A | baseline | 4 | 20261127-090232 | no plan | 13 manager calls, 104k new tokens; refused: tool call written as text; modules/tasks missing |
| Y1A | baseline | 16 | 20261128-064903 | no plan | 11 manager calls, 103k new tokens; refused: assumptions not a list |
| Y1A | baseline | 18 | 20261128-081712 | no plan | 11 manager calls, 102k new tokens; refused: assumptions not a list; tests_reaching not a full class name |
| Y1A | baseline | 19 | 20261128-085430 | no plan | 8 manager calls, 105k new tokens; refused: tool call written as text; tester task missing or not after the coder |
| Y1A | ri_manager | 4 | 20261127-090643 | required bean | 3 failing classes (FulfilmentAdminListenerTest, BookingNotificationListenerTest, PickupNotificationListenerTest); missing bean `com.example.demo.catalog.SocialProofCurationSource` |
| Y1B | baseline | 1 | 20261127-140737 | required bean | 3 failing classes (FulfilmentAdminListenerTest, BookingNotificationListenerTest, PickupNotificationListenerTest); missing bean `com.example.demo.catalog.CuratedSocialProofSource` |
| Y1B | baseline | 5 | 20261127-171328 | no plan | 9 manager calls, 109k new tokens; refused: tool call written as text; tests_reaching not a full class name |
| Y1B | baseline | 7 | 20261127-183512 | no plan | 7 manager calls, 102k new tokens; refused: tool call written as text |
| Y1B | baseline | 9 | 20261127-195528 | required bean | 3 failing classes (FulfilmentAdminListenerTest, BookingNotificationListenerTest, PickupNotificationListenerTest); missing bean `com.example.demo.catalog.SocialProofCurationSource` |
| Y1B | baseline | 14 | 20261128-130209 | no plan | 9 manager calls, 102k new tokens; refused: tests_reaching not a full class name |
| Y1B | baseline | 17 | 20261129-150512 | no plan | 10 manager calls, 101k new tokens; refused: assumptions not a list |
| Y1B | ri_manager | 11 | 20261128-111004 | no plan | 8 manager calls, 104k new tokens; refused: assumptions not a list; tests_reaching not a full class name |
| Y1B | ri_manager+gate | 10 | 20261128-105206 | no plan | 7 manager calls, 101k new tokens; refused: assumptions not a list; assumptions not a list |
| Y1C | baseline | 3 | 20261127-221433 | no plan | 9 manager calls, 109k new tokens; refused: assumptions not a list; field not a list |
| Y1C | baseline | 5 | 20261127-233134 | no plan | 9 manager calls, 105k new tokens; refused: tool call written as text; tests_reaching not a full class name |
| Y1C | baseline | 6 | 20261128-000337 | no plan | 11 manager calls, 100k new tokens; refused: tests_reaching not a full class name |
| Y1C | baseline | 7 | 20261128-003722 | no plan | 10 manager calls, 113k new tokens; refused: tool call written as text; tool call written as text |
| Y1C | baseline | 10 | 20261129-170556 | no plan | 10 manager calls, 105k new tokens; refused: tool call written as text; tests_reaching not a full class name |
| Y1C | baseline | 11 | 20261129-173913 | no plan | 11 manager calls, 101k new tokens; refused: assumptions not a list |
| Y1C | baseline | 15 | 20261129-203213 | no plan | 11 manager calls, 101k new tokens; refused: tool call written as text |
| Y1C | ri_manager | 11 | 20261129-174321 | required bean | 3 failing classes (FulfilmentAdminListenerTest, BookingNotificationListenerTest, PickupNotificationListenerTest); missing bean `com.example.demo.catalog.ExcursionSocialProofCuration` |
| Y1C | ri_manager+gate | 8 | 20261128-014139 | required bean | 3 failing classes (FulfilmentAdminListenerTest, BookingNotificationListenerTest, PickupNotificationListenerTest); missing bean `com.example.demo.catalog.SocialProofCurationSource` |

### finish refusals over all runs

Every refused `finish` call of every run (solved runs included: there the manager corrected the result in time).

| Refusal | baseline | ri_manager | ri_manager+gate |
|---|---|---|---|
| assumptions not a list | 22 | 22 | 20 |
| tool call written as text | 15 | 6 | 9 |
| tests_reaching not a full class name | 10 | 7 | 2 |
| field not a list | 2 | 5 | 4 |
| tester task missing or not after the coder | 6 | 2 | 2 |
| unknown field | 2 | 2 | 1 |
| modules/tasks missing | 2 | 0 | 0 |
| file path does not exist | 0 | 0 | 1 |
| runs with at least one refusal | 43/60 | 32/60 | 31/60 |

## 5. RI queries

Every call of an `ri_*` tool in the two RI conditions (120 runs), from `trace.jsonl`. *hit* = a non-empty answer; *empty* = a valid answer without items; *error* = the RI refused the call (*nothing matches*, invalid arguments). Manager = planning and repair rounds; coder = the coder's own `ri_violations` calls in ri_manager+gate. The automatic gate checks after a patch are not calls and are not counted here (gate objections: section 3).

| Tool | Role | Calls | Runs with the call | Hit | Empty | Error | Hit rate |
|---|---|---|---|---|---|---|---|
| `ri_modules` | manager | 153 | 119 | 151 | 1 | 1 | 99 % |
| `ri_violations` | manager | 112 | 111 | 0 | 112 | 0 | 0 % |
| `ri_violations` | coder | 42 | 37 | 4 | 38 | 0 | 10 % |
| `ri_trace` | manager | 212 | 109 | 212 | 0 | 0 | 100 % |
| `ri_tests` | manager | 283 | 105 | 224 | 0 | 59 | 79 % |
| `ri_methods` | manager | 102 | 39 | 100 | 0 | 2 | 98 % |
| `ri_endpoints` | manager | 34 | 34 | 31 | 3 | 0 | 91 % |

Per condition:

| Condition | RI calls | Per run | Hit rate without `ri_violations` | `ri_violations` empty |
|---|---|---|---|---|
| ri_manager | 464 | 7.7 | 370/408 (91 %) | 56/56 |
| ri_manager+gate | 474 | 7.9 | 348/376 (93 %) | 94/98 |

Reasons of the refused calls:

| Tool | Reason | Calls |
|---|---|---|
| `ri_tests` | type given, not Type.method | 37 |
| `ri_tests` | fully qualified name | 12 |
| `ri_tests` | endpoint not found (wrong verb or path) | 10 |
| `ri_methods` | invalid arguments | 2 |
| `ri_modules` | unknown module (not created yet) | 1 |

`ri_violations` answers empty in almost every call, and that is the right answer: Y1 starts from the green project, so there is no violation before the change; the few hits are coder calls after a patch that had introduced one. The refused `ri_tests` calls name a target the RI does not resolve by its rules (a type or a controller instead of `Type.method`, a fully qualified name, the endpoint with the wrong verb: it is `PUT`, not `POST`); the RI answered *nothing matches* and named the accepted forms. The misses are input errors of the manager, not wrong answers of the RI.

## 6. All runs

Columns: calls = manager / coder / tester model calls; reads = `read_file`; search = `search_code`, `list_files`, `git_status`, `git_diff`; RI = `ri_*` tools; patches = `apply_patch`; tests = `run_tests`, `build_validate`, `run_command`; finish = `finish` calls; plan = planning rounds including repairs; time = agent phase in seconds; tokens in thousands; suite = tests run / failed.

### Y1A

| Cond | Rep | Run id | Exp | Solved | P1-P6 | Suite | Files | Calls m/c/t | Reads | Search | RI | Patches | Tests | Finish | Plan rounds | Gate | Time | Fresh | Cached | Out | Weighted |
|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|
| baseline | 1 | 20261127-001945 | 837345fc | no plan | + x + + + x | 0/0 | 0 | 11/0/0 | 23 | 17 | 0 | 0 | 0 | 1 | 1 | - | 88 | 83k | 356k | 18k | 211k |
| baseline | 2 | 20261127-073309 | b94a51ca | yes | + + + + + + | 3210/0 | 19 | 11/11/2 | 44 | 27 | 0 | 3 | 3 | 3 | 1 | - | 410 | 159k | 795k | 55k | 512k |
| baseline | 3 | 20261127-081829 | b94a51ca | yes | + + + + + + | 3210/0 | 20 | 11/12/2 | 39 | 21 | 0 | 3 | 2 | 6 | 1 | - | 415 | 175k | 942k | 67k | 602k |
| baseline | 4 | 20261127-090232 | b94a51ca | no plan | + x + + + x | 0/0 | 0 | 13/0/0 | 25 | 20 | 0 | 0 | 0 | 2 | 1 | - | 94 | 84k | 475k | 21k | 235k |
| baseline | 5 | 20261127-093628 | b94a51ca | yes | + + + + + + | 3210/0 | 20 | 10/14/2 | 37 | 31 | 0 | 2 | 3 | 3 | 1 | - | 422 | 156k | 971k | 51k | 506k |
| baseline | 6 | 20261127-101956 | b94a51ca | yes | + + + + + + | 3210/0 | 20 | 12/11/3 | 42 | 31 | 0 | 2 | 4 | 4 | 1 | - | 425 | 151k | 777k | 42k | 439k |
| baseline | 7 | 20261127-111006 | b94a51ca | yes | + + + + + + | 3210/0 | 21 | 10/9/2 | 32 | 21 | 0 | 1 | 3 | 4 | 1 | - | 421 | 145k | 661k | 52k | 469k |
| baseline | 8 | 20261127-115050 | b94a51ca | yes | + + + + + + | 3210/0 | 23 | 9/14/2 | 36 | 28 | 0 | 3 | 3 | 3 | 1 | - | 452 | 161k | 959k | 63k | 570k |
| baseline | 9 | 20261127-123606 | b94a51ca | yes | + + + + + + | 3210/0 | 22 | 10/13/2 | 45 | 21 | 0 | 2 | 5 | 4 | 1 | - | 364 | 168k | 987k | 55k | 544k |
| baseline | 10 | 20261127-132224 | b94a51ca | yes | + + + + + + | 3210/0 | 22 | 10/8/3 | 31 | 17 | 0 | 2 | 4 | 4 | 1 | - | 479 | 153k | 646k | 53k | 483k |
| baseline | 11 | 20261128-024020 | a7c30ba1 | yes | + + + + + + | 3210/0 | 21 | 12/11/2 | 42 | 27 | 0 | 3 | 4 | 4 | 1 | - | 430 | 165k | 896k | 47k | 488k |
| baseline | 12 | 20261128-032955 | a7c30ba1 | yes | + + + + + + | 3210/0 | 19 | 11/14/2 | 39 | 20 | 0 | 1 | 3 | 5 | 1 | - | 402 | 159k | 1060k | 45k | 491k |
| baseline | 13 | 20261128-041713 | a7c30ba1 | yes | + + + + + + | 3210/0 | 21 | 18/19/2 | 66 | 40 | 0 | 6 | 4 | 6 | 2 | - | 599 | 239k | 1241k | 81k | 767k |
| baseline | 14 | 20261128-050950 | a7c30ba1 | yes | + + + + + + | 3210/0 | 22 | 12/11/2 | 43 | 26 | 0 | 1 | 3 | 4 | 1 | - | 454 | 164k | 889k | 51k | 509k |
| baseline | 15 | 20261128-060042 | a7c30ba1 | yes | + + + + + + | 3210/0 | 20 | 10/11/2 | 36 | 26 | 0 | 5 | 3 | 3 | 1 | - | 432 | 137k | 770k | 34k | 385k |
| baseline | 16 | 20261128-064903 | a7c30ba1 | no plan | + x + + + x | 0/0 | 0 | 11/0/0 | 22 | 19 | 0 | 0 | 0 | 1 | 1 | - | 87 | 84k | 395k | 19k | 221k |
| baseline | 17 | 20261128-072540 | a7c30ba1 | yes | + + + + + + | 3210/0 | 20 | 8/12/4 | 34 | 24 | 0 | 2 | 5 | 4 | 1 | - | 465 | 148k | 738k | 55k | 495k |
| baseline | 18 | 20261128-081712 | a7c30ba1 | no plan | + x + + + x | 0/0 | 0 | 11/0/0 | 20 | 11 | 0 | 0 | 0 | 2 | 1 | - | 106 | 78k | 363k | 24k | 233k |
| baseline | 19 | 20261128-085430 | a7c30ba1 | no plan | + x + + + x | 0/0 | 0 | 8/0/0 | 16 | 10 | 0 | 0 | 0 | 2 | 1 | - | 81 | 88k | 322k | 17k | 206k |
| baseline | 20 | 20261128-093316 | a7c30ba1 | yes | + + + + + + | 3210/0 | 21 | 9/13/2 | 42 | 16 | 0 | 3 | 4 | 3 | 1 | - | 432 | 168k | 985k | 54k | 534k |
| ri_manager | 1 | 20261127-002412 | 837345fc | yes | + + + + + + | 3210/0 | 21 | 8/17/2 | 41 | 26 | 10 | 1 | 3 | 3 | 1 | - | 470 | 168k | 1115k | 48k | 519k |
| ri_manager | 2 | 20261127-074750 | b94a51ca | yes | + + + + + + | 3210/0 | 22 | 8/14/3 | 33 | 19 | 10 | 3 | 4 | 3 | 1 | - | 399 | 150k | 962k | 51k | 502k |
| ri_manager | 3 | 20261127-083316 | b94a51ca | yes | + + + + + + | 3210/0 | 20 | 9/12/2 | 32 | 18 | 8 | 2 | 3 | 4 | 1 | - | 419 | 150k | 835k | 48k | 475k |
| ri_manager | 4 | 20261127-090643 | b94a51ca | required bean | + + + + + + | 3208/3 | 22 | 10/14/2 | 35 | 25 | 7 | 2 | 4 | 3 | 1 | - | 455 | 143k | 1030k | 47k | 480k |
| ri_manager | 5 | 20261127-095115 | b94a51ca | yes | + + + + + + | 3210/0 | 21 | 7/12/2 | 27 | 22 | 8 | 4 | 3 | 4 | 1 | - | 331 | 136k | 624k | 47k | 432k |
| ri_manager | 6 | 20261127-103636 | b94a51ca | yes | + + + + + + | 3210/0 | 21 | 10/13/2 | 29 | 18 | 8 | 5 | 3 | 4 | 1 | - | 413 | 140k | 912k | 54k | 503k |
| ri_manager | 7 | 20261127-112411 | b94a51ca | yes | + + + + + + | 3210/0 | 20 | 8/15/2 | 31 | 25 | 10 | 2 | 3 | 4 | 1 | - | 399 | 150k | 957k | 45k | 471k |
| ri_manager | 8 | 20261127-120620 | b94a51ca | yes | + + + + + + | 3210/0 | 20 | 10/15/2 | 32 | 28 | 10 | 3 | 3 | 3 | 1 | - | 382 | 132k | 957k | 47k | 463k |
| ri_manager | 9 | 20261127-125217 | b94a51ca | yes | + + + + + + | 3210/0 | 20 | 11/12/2 | 38 | 22 | 5 | 1 | 3 | 4 | 1 | - | 413 | 152k | 907k | 49k | 487k |
| ri_manager | 10 | 20261127-133830 | b94a51ca | yes | + + + + + + | 3210/0 | 20 | 10/9/2 | 29 | 16 | 7 | 3 | 3 | 3 | 1 | - | 374 | 125k | 695k | 41k | 402k |
| ri_manager | 11 | 20261128-025619 | a7c30ba1 | yes | + + + + + + | 3210/0 | 19 | 11/17/3 | 36 | 29 | 10 | 2 | 4 | 5 | 1 | - | 527 | 174k | 1376k | 56k | 593k |
| ri_manager | 12 | 20261128-034533 | a7c30ba1 | yes | + + + + + + | 3210/0 | 20 | 8/16/2 | 37 | 26 | 4 | 2 | 4 | 4 | 1 | - | 429 | 156k | 1064k | 42k | 473k |
| ri_manager | 13 | 20261128-043611 | a7c30ba1 | yes | + + + + + + | 3210/0 | 20 | 10/9/2 | 36 | 26 | 5 | 2 | 4 | 4 | 1 | - | 420 | 156k | 772k | 49k | 480k |
| ri_manager | 14 | 20261128-052609 | a7c30ba1 | yes | + + + + + + | 3210/0 | 22 | 10/12/2 | 34 | 21 | 10 | 3 | 4 | 4 | 1 | - | 563 | 164k | 971k | 54k | 533k |
| ri_manager | 15 | 20261128-061631 | a7c30ba1 | yes | + + + + + + | 3210/0 | 22 | 8/13/2 | 35 | 18 | 5 | 3 | 3 | 4 | 1 | - | 468 | 180k | 942k | 66k | 603k |
| ri_manager | 16 | 20261128-065326 | a7c30ba1 | yes | + + + + + + | 3210/0 | 20 | 8/10/2 | 34 | 17 | 7 | 2 | 3 | 3 | 1 | - | 446 | 146k | 666k | 50k | 461k |
| ri_manager | 17 | 20261128-074159 | a7c30ba1 | yes | + + + + + + | 3210/0 | 21 | 13/19/4 | 42 | 26 | 8 | 4 | 5 | 7 | 2 | - | 668 | 195k | 1161k | 62k | 621k |
| ri_manager | 18 | 20261128-082156 | a7c30ba1 | yes | + + + + + + | 3210/0 | 20 | 11/16/4 | 32 | 18 | 14 | 5 | 4 | 4 | 1 | - | 444 | 140k | 1125k | 46k | 484k |
| ri_manager | 19 | 20261128-085844 | a7c30ba1 | yes | + + + + + + | 3210/0 | 22 | 9/14/2 | 34 | 20 | 9 | 2 | 3 | 3 | 1 | - | 464 | 161k | 934k | 54k | 522k |
| ri_manager | 20 | 20261128-094912 | a7c30ba1 | yes | + + + + + + | 3210/0 | 22 | 9/13/2 | 30 | 22 | 7 | 5 | 3 | 3 | 1 | - | 405 | 131k | 817k | 47k | 449k |
| ri_manager+gate | 1 | 20261127-004114 | 837345fc | yes | + + + + + + | 3210/0 | 20 | 9/14/2 | 36 | 21 | 10 | 5 | 3 | 3 | 1 | 0 | 490 | 145k | 887k | 41k | 436k |
| ri_manager+gate | 2 | 20261127-080218 | b94a51ca | yes | + + + + + + | 3210/0 | 22 | 8/13/2 | 30 | 24 | 7 | 4 | 4 | 4 | 1 | 0 | 467 | 167k | 933k | 64k | 578k |
| ri_manager+gate | 3 | 20261127-084825 | b94a51ca | yes | + + + + + + | 3210/0 | 20 | 10/10/2 | 35 | 23 | 8 | 2 | 3 | 3 | 1 | 0 | 380 | 136k | 724k | 46k | 439k |
| ri_manager+gate | 4 | 20261127-092205 | b94a51ca | yes | + + + + + + | 3210/0 | 20 | 10/11/2 | 28 | 15 | 13 | 3 | 3 | 4 | 1 | 0 | 390 | 132k | 739k | 48k | 448k |
| ri_manager+gate | 5 | 20261127-100508 | b94a51ca | yes | + + + + + + | 3210/0 | 19 | 11/11/2 | 28 | 18 | 11 | 2 | 3 | 4 | 1 | 1 | 406 | 137k | 804k | 42k | 428k |
| ri_manager+gate | 6 | 20261127-105236 | b94a51ca | yes | + + + + + + | 3210/0 | 22 | 10/19/2 | 33 | 23 | 13 | 7 | 5 | 5 | 1 | 4 | 609 | 157k | 1362k | 51k | 548k |
| ri_manager+gate | 7 | 20261127-113755 | b94a51ca | yes | + + + + + + | 3210/0 | 20 | 8/11/2 | 31 | 23 | 6 | 1 | 3 | 3 | 1 | 0 | 347 | 134k | 639k | 40k | 396k |
| ri_manager+gate | 8 | 20261127-122015 | b94a51ca | yes | + + + + + + | 3210/0 | 18 | 9/12/2 | 33 | 21 | 7 | 6 | 4 | 4 | 1 | 0 | 494 | 150k | 818k | 43k | 445k |
| ri_manager+gate | 9 | 20261127-130721 | b94a51ca | yes | + + + + + + | 3210/0 | 20 | 8/17/2 | 33 | 22 | 7 | 7 | 3 | 4 | 1 | 2 | 408 | 148k | 1077k | 48k | 494k |
| ri_manager+gate | 10 | 20261127-135251 | b94a51ca | yes | + + + + + + | 3210/0 | 21 | 9/11/2 | 32 | 20 | 8 | 2 | 2 | 4 | 1 | 0 | 380 | 171k | 877k | 54k | 529k |
| ri_manager+gate | 11 | 20261128-031356 | a7c30ba1 | yes | + + + + + + | 3210/0 | 21 | 10/9/2 | 33 | 20 | 11 | 1 | 3 | 4 | 1 | 0 | 441 | 150k | 684k | 46k | 450k |
| ri_manager+gate | 12 | 20261128-040141 | a7c30ba1 | yes | + + + + + + | 3210/0 | 19 | 8/12/2 | 32 | 22 | 8 | 3 | 3 | 3 | 1 | 0 | 412 | 137k | 735k | 48k | 452k |
| ri_manager+gate | 13 | 20261128-045159 | a7c30ba1 | yes | + + + + + + | 3210/0 | 19 | 11/14/2 | 37 | 23 | 11 | 2 | 5 | 4 | 1 | 0 | 548 | 158k | 1092k | 47k | 501k |
| ri_manager+gate | 14 | 20261128-054430 | a7c30ba1 | yes | + + + + + + | 3210/0 | 20 | 12/16/3 | 34 | 28 | 12 | 1 | 4 | 4 | 1 | 0 | 457 | 159k | 1260k | 49k | 530k |
| ri_manager+gate | 15 | 20261128-063339 | a7c30ba1 | yes | + + + + + + | 3210/0 | 20 | 8/13/2 | 33 | 19 | 8 | 4 | 3 | 3 | 1 | 0 | 398 | 155k | 906k | 41k | 453k |
| ri_manager+gate | 16 | 20261128-070934 | a7c30ba1 | yes | + + + + + + | 3210/0 | 19 | 10/15/2 | 38 | 26 | 7 | 3 | 3 | 4 | 1 | 1 | 452 | 157k | 1104k | 44k | 485k |
| ri_manager+gate | 17 | 20261128-080136 | a7c30ba1 | yes | + + + + + + | 3210/0 | 20 | 9/14/2 | 34 | 20 | 9 | 2 | 4 | 3 | 1 | 0 | 431 | 161k | 1070k | 46k | 499k |
| ri_manager+gate | 18 | 20261128-083755 | a7c30ba1 | yes | + + + + + + | 3210/0 | 20 | 11/11/2 | 32 | 21 | 9 | 1 | 4 | 4 | 1 | 0 | 486 | 151k | 905k | 45k | 464k |
| ri_manager+gate | 19 | 20261128-091501 | a7c30ba1 | yes | + + + + + + | 3210/0 | 22 | 12/16/2 | 30 | 36 | 11 | 5 | 4 | 6 | 2 | 0 | 574 | 186k | 849k | 85k | 694k |
| ri_manager+gate | 20 | 20261128-100456 | a7c30ba1 | yes | + + + + + + | 3210/0 | 22 | 11/13/2 | 37 | 20 | 12 | 4 | 3 | 4 | 1 | 1 | 463 | 162k | 1128k | 52k | 536k |

### Y1B

| Cond | Rep | Run id | Exp | Solved | P1-P6 | Suite | Files | Calls m/c/t | Reads | Search | RI | Patches | Tests | Finish | Plan rounds | Gate | Time | Fresh | Cached | Out | Weighted |
|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|
| baseline | 1 | 20261127-140737 | b94a51ca | required bean | + + + + + + | 3208/3 | 21 | 8/13/2 | 34 | 25 | 0 | 1 | 3 | 3 | 1 | - | 438 | 185k | 945k | 48k | 517k |
| baseline | 2 | 20261127-145341 | b94a51ca | yes | + + + + + + | 3210/0 | 24 | 10/13/2 | 34 | 31 | 0 | 2 | 3 | 3 | 1 | - | 438 | 156k | 892k | 49k | 488k |
| baseline | 3 | 20261127-153803 | b94a51ca | yes | + + + + + + | 3210/0 | 23 | 11/10/2 | 38 | 23 | 0 | 3 | 3 | 4 | 1 | - | 497 | 159k | 723k | 67k | 566k |
| baseline | 4 | 20261127-162815 | b94a51ca | yes | + + + + + + | 3210/0 | 20 | 12/14/2 | 42 | 24 | 0 | 2 | 5 | 4 | 1 | - | 498 | 176k | 1139k | 48k | 530k |
| baseline | 5 | 20261127-171328 | b94a51ca | no plan | + x + + + x | 0/0 | 0 | 9/0/0 | 16 | 15 | 0 | 0 | 0 | 2 | 1 | - | 109 | 83k | 265k | 26k | 240k |
| baseline | 6 | 20261127-174724 | b94a51ca | yes | + + + + + + | 3210/0 | 21 | 12/11/2 | 36 | 20 | 0 | 1 | 4 | 4 | 1 | - | 430 | 158k | 928k | 48k | 490k |
| baseline | 7 | 20261127-183512 | b94a51ca | no plan | + x + + + x | 0/0 | 0 | 7/0/0 | 15 | 14 | 0 | 0 | 0 | 1 | 1 | - | 90 | 81k | 182k | 21k | 203k |
| baseline | 8 | 20261127-190939 | b94a51ca | yes | + + + + + + | 3210/0 | 23 | 10/11/2 | 38 | 27 | 0 | 1 | 3 | 3 | 1 | - | 410 | 165k | 831k | 43k | 461k |
| baseline | 9 | 20261127-195528 | b94a51ca | required bean | + + + + + + | 3208/3 | 23 | 10/13/2 | 39 | 19 | 0 | 4 | 3 | 4 | 1 | - | 452 | 153k | 845k | 54k | 505k |
| baseline | 10 | 20261128-102121 | a7c30ba1 | yes | + + + + + + | 3210/0 | 22 | 10/10/2 | 42 | 24 | 0 | 3 | 3 | 4 | 1 | - | 388 | 153k | 745k | 41k | 432k |
| baseline | 11 | 20261128-105624 | a7c30ba1 | yes | + + + + + + | 3210/0 | 21 | 11/11/2 | 39 | 26 | 0 | 2 | 3 | 3 | 1 | - | 370 | 162k | 839k | 50k | 494k |
| baseline | 12 | 20261128-112815 | a7c30ba1 | yes | + + + + + + | 3210/0 | 23 | 10/13/2 | 40 | 21 | 0 | 2 | 3 | 4 | 1 | - | 447 | 180k | 948k | 60k | 577k |
| baseline | 13 | 20261128-121237 | a7c30ba1 | yes | + + + + + + | 3210/0 | 21 | 10/18/2 | 30 | 25 | 0 | 4 | 6 | 3 | 1 | - | 542 | 143k | 1099k | 41k | 458k |
| baseline | 14 | 20261128-130209 | a7c30ba1 | no plan | + x + + + x | 0/0 | 0 | 9/0/0 | 22 | 14 | 0 | 0 | 0 | 1 | 1 | - | 86 | 83k | 284k | 19k | 207k |
| baseline | 15 | 20261129-133558 | a7c30ba1 | yes | + + + + + + | 3210/0 | 22 | 12/11/2 | 37 | 30 | 0 | 2 | 3 | 4 | 1 | - | 389 | 162k | 910k | 43k | 470k |
| baseline | 16 | 20261129-142253 | a7c30ba1 | yes | + + + + + + | 3210/0 | 20 | 10/14/2 | 35 | 22 | 0 | 1 | 3 | 4 | 1 | - | 411 | 157k | 955k | 48k | 492k |
| baseline | 17 | 20261129-150512 | a7c30ba1 | no plan | + x + + + x | 0/0 | 0 | 10/0/0 | 17 | 14 | 0 | 0 | 0 | 1 | 1 | - | 92 | 81k | 321k | 20k | 215k |
| baseline | 18 | 20261129-153930 | a7c30ba1 | yes | + + + + + + | 3210/0 | 24 | 10/14/2 | 43 | 28 | 0 | 2 | 3 | 3 | 1 | - | 412 | 168k | 1025k | 48k | 511k |
| baseline | 19 | 20261129-162201 | a7c30ba1 | yes | + + + + + + | 3210/0 | 21 | 10/14/2 | 30 | 26 | 0 | 4 | 3 | 4 | 1 | - | 468 | 171k | 1038k | 48k | 515k |
| baseline | 20 | 20261201-000352 | 68bbcfe6 | yes | + + + + + + | 3210/0 | 23 | 10/12/2 | 34 | 24 | 0 | 3 | 3 | 4 | 1 | - | 477 | 177k | 954k | 65k | 597k |
| ri_manager | 1 | 20261127-142307 | b94a51ca | yes | + + + + + + | 3210/0 | 21 | 8/15/2 | 29 | 23 | 6 | 10 | 3 | 3 | 1 | - | 360 | 131k | 803k | 37k | 397k |
| ri_manager | 2 | 20261127-150905 | b94a51ca | yes | + + + + + + | 3210/0 | 21 | 9/14/2 | 28 | 21 | 6 | 2 | 3 | 5 | 1 | - | 394 | 151k | 975k | 46k | 481k |
| ri_manager | 3 | 20261127-155435 | b94a51ca | yes | + + + + + + | 3210/0 | 20 | 8/17/3 | 26 | 24 | 9 | 4 | 5 | 4 | 1 | - | 579 | 156k | 1005k | 55k | 532k |
| ri_manager | 4 | 20261127-164536 | b94a51ca | yes | + + + + + + | 3210/0 | 22 | 9/11/2 | 29 | 19 | 6 | 2 | 3 | 4 | 1 | - | 365 | 132k | 693k | 43k | 414k |
| ri_manager | 5 | 20261127-171757 | b94a51ca | yes | + + + + + + | 3210/0 | 21 | 9/17/2 | 37 | 21 | 11 | 4 | 3 | 4 | 1 | - | 376 | 171k | 1320k | 46k | 535k |
| ri_manager | 6 | 20261127-180245 | b94a51ca | yes | + + + + + + | 3210/0 | 23 | 7/13/2 | 27 | 16 | 11 | 4 | 4 | 4 | 1 | - | 464 | 156k | 857k | 56k | 519k |
| ri_manager | 7 | 20261127-183931 | b94a51ca | yes | + + + + + + | 3210/0 | 20 | 8/10/2 | 33 | 17 | 13 | 1 | 3 | 3 | 1 | - | 394 | 152k | 655k | 48k | 458k |
| ri_manager | 8 | 20261127-192435 | b94a51ca | yes | + + + + + + | 3210/0 | 20 | 7/12/6 | 33 | 22 | 5 | 7 | 6 | 3 | 1 | - | 459 | 153k | 786k | 39k | 428k |
| ri_manager | 9 | 20261127-201107 | b94a51ca | yes | + + + + + + | 3210/0 | 22 | 9/14/2 | 32 | 28 | 7 | 2 | 3 | 4 | 1 | - | 475 | 160k | 959k | 58k | 547k |
| ri_manager | 10 | 20261128-103527 | a7c30ba1 | yes | + + + + + + | 3210/0 | 20 | 10/14/2 | 33 | 18 | 10 | 5 | 6 | 4 | 1 | - | 555 | 161k | 1073k | 50k | 516k |
| ri_manager | 11 | 20261128-111004 | a7c30ba1 | no plan | + x + + + x | 0/0 | 0 | 8/0/0 | 13 | 8 | 7 | 0 | 0 | 2 | 1 | - | 109 | 78k | 288k | 26k | 238k |
| ri_manager | 12 | 20261128-114345 | a7c30ba1 | yes | + + + + + + | 3210/0 | 20 | 7/16/2 | 32 | 24 | 5 | 5 | 3 | 3 | 1 | - | 456 | 148k | 966k | 52k | 506k |
| ri_manager | 13 | 20261128-122915 | a7c30ba1 | yes | + + + + + + | 3210/0 | 21 | 7/15/2 | 26 | 20 | 6 | 2 | 3 | 3 | 1 | - | 394 | 140k | 893k | 52k | 487k |
| ri_manager | 14 | 20261128-130612 | a7c30ba1 | yes | + + + + + + | 3210/0 | 22 | 7/8/2 | 24 | 16 | 7 | 1 | 3 | 3 | 1 | - | 372 | 115k | 432k | 42k | 369k |
| ri_manager | 15 | 20261129-134945 | a7c30ba1 | yes | + + + + + + | 3210/0 | 20 | 7/15/2 | 35 | 23 | 4 | 3 | 4 | 3 | 1 | - | 472 | 135k | 849k | 43k | 434k |
| ri_manager | 16 | 20261129-143708 | a7c30ba1 | yes | + + + + + + | 3210/0 | 23 | 9/9/3 | 32 | 21 | 5 | 1 | 4 | 3 | 1 | - | 372 | 146k | 729k | 39k | 416k |
| ri_manager | 17 | 20261129-150917 | a7c30ba1 | yes | + + + + + + | 3210/0 | 20 | 9/16/3 | 25 | 21 | 8 | 4 | 4 | 5 | 1 | - | 535 | 148k | 1066k | 55k | 529k |
| ri_manager | 18 | 20261129-155347 | a7c30ba1 | yes | + + + + + + | 3210/0 | 22 | 9/14/2 | 38 | 27 | 8 | 3 | 3 | 3 | 1 | - | 407 | 157k | 980k | 58k | 543k |
| ri_manager | 19 | 20261129-163716 | a7c30ba1 | yes | + + + + + + | 3210/0 | 20 | 7/11/3 | 31 | 15 | 8 | 3 | 5 | 3 | 1 | - | 443 | 122k | 608k | 38k | 372k |
| ri_manager | 20 | 20261201-001920 | 68bbcfe6 | yes | + + + + + + | 3210/0 | 21 | 7/18/2 | 39 | 27 | 11 | 2 | 4 | 3 | 1 | - | 547 | 175k | 1214k | 50k | 547k |
| ri_manager+gate | 1 | 20261127-143711 | b94a51ca | yes | + + + + + + | 3210/0 | 20 | 8/17/2 | 23 | 20 | 11 | 4 | 4 | 4 | 1 | 0 | 505 | 147k | 1100k | 46k | 485k |
| ri_manager+gate | 2 | 20261127-152345 | b94a51ca | yes | + + + + + + | 3210/0 | 20 | 7/13/2 | 33 | 19 | 7 | 2 | 3 | 3 | 1 | 0 | 366 | 149k | 784k | 37k | 414k |
| ri_manager+gate | 3 | 20261127-161249 | b94a51ca | yes | + + + + + + | 3210/0 | 22 | 7/12/2 | 33 | 23 | 11 | 3 | 3 | 3 | 1 | 0 | 441 | 133k | 694k | 50k | 452k |
| ri_manager+gate | 4 | 20261127-165930 | b94a51ca | yes | + + + + + + | 3210/0 | 21 | 8/14/2 | 33 | 22 | 6 | 4 | 3 | 3 | 1 | 1 | 368 | 156k | 940k | 39k | 446k |
| ri_manager+gate | 5 | 20261127-173204 | b94a51ca | yes | + + + + + + | 3210/0 | 22 | 8/21/2 | 29 | 29 | 5 | 14 | 3 | 6 | 1 | 0 | 439 | 143k | 1317k | 49k | 518k |
| ri_manager+gate | 6 | 20261127-181829 | b94a51ca | yes | + + + + + + | 3210/0 | 21 | 5/15/3 | 29 | 18 | 7 | 5 | 5 | 3 | 1 | 0 | 517 | 134k | 808k | 37k | 401k |
| ri_manager+gate | 7 | 20261127-185418 | b94a51ca | yes | + + + + + + | 3210/0 | 21 | 5/12/3 | 25 | 17 | 6 | 1 | 4 | 4 | 1 | 0 | 431 | 150k | 710k | 43k | 436k |
| ri_manager+gate | 8 | 20261127-194023 | b94a51ca | yes | + + + + + + | 3210/0 | 21 | 6/11/2 | 27 | 23 | 9 | 1 | 3 | 3 | 1 | 0 | 379 | 133k | 611k | 41k | 399k |
| ri_manager+gate | 9 | 20261127-202706 | b94a51ca | yes | + + + + + + | 3210/0 | 20 | 8/14/4 | 33 | 25 | 4 | 4 | 3 | 3 | 1 | 0 | 408 | 167k | 1052k | 47k | 508k |
| ri_manager+gate | 10 | 20261128-105206 | a7c30ba1 | no plan | + x + + + x | 0/0 | 0 | 7/0/0 | 14 | 6 | 9 | 0 | 0 | 2 | 1 | 0 | 105 | 76k | 213k | 26k | 225k |
| ri_manager+gate | 11 | 20261128-111430 | a7c30ba1 | yes | + + + + + + | 3210/0 | 22 | 6/12/2 | 24 | 14 | 7 | 4 | 3 | 4 | 1 | 1 | 336 | 130k | 670k | 48k | 439k |
| ri_manager+gate | 12 | 20261128-115854 | a7c30ba1 | yes | + + + + + + | 3210/0 | 21 | 7/12/2 | 36 | 21 | 7 | 3 | 2 | 4 | 1 | 0 | 363 | 158k | 711k | 58k | 519k |
| ri_manager+gate | 13 | 20261128-124324 | a7c30ba1 | yes | + + + + + + | 3210/0 | 23 | 6/22/2 | 27 | 28 | 7 | 3 | 6 | 3 | 1 | 2 | 679 | 151k | 1442k | 46k | 527k |
| ri_manager+gate | 14 | 20261128-132048 | a7c30ba1 | yes | + + + + + + | 3210/0 | 19 | 8/14/2 | 28 | 22 | 7 | 4 | 4 | 3 | 1 | 0 | 471 | 154k | 972k | 42k | 459k |
| ri_manager+gate | 15 | 20261129-140514 | a7c30ba1 | yes | + + + + + + | 3210/0 | 20 | 7/21/2 | 25 | 25 | 7 | 4 | 4 | 4 | 1 | 1 | 590 | 132k | 1103k | 46k | 471k |
| ri_manager+gate | 16 | 20261129-145048 | a7c30ba1 | yes | + + + + + + | 3210/0 | 22 | 7/12/2 | 33 | 30 | 4 | 1 | 3 | 3 | 1 | 0 | 419 | 165k | 804k | 49k | 488k |
| ri_manager+gate | 17 | 20261129-152553 | a7c30ba1 | yes | + + + + + + | 3210/0 | 21 | 9/15/2 | 32 | 27 | 7 | 3 | 3 | 3 | 1 | 1 | 366 | 138k | 913k | 41k | 433k |
| ri_manager+gate | 18 | 20261129-160809 | a7c30ba1 | yes | + + + + + + | 3210/0 | 21 | 7/10/2 | 30 | 18 | 7 | 2 | 3 | 3 | 1 | 0 | 370 | 122k | 529k | 39k | 371k |
| ri_manager+gate | 19 | 20261129-165200 | a7c30ba1 | yes | + + + + + + | 3210/0 | 21 | 6/10/2 | 29 | 19 | 4 | 1 | 3 | 3 | 1 | 0 | 402 | 135k | 519k | 44k | 409k |
| ri_manager+gate | 20 | 20261201-003614 | 68bbcfe6 | yes | + + + + + + | 3210/0 | 21 | 8/14/2 | 34 | 26 | 8 | 2 | 4 | 4 | 1 | 0 | 515 | 154k | 822k | 61k | 542k |

### Y1C

| Cond | Rep | Run id | Exp | Solved | P1-P6 | Suite | Files | Calls m/c/t | Reads | Search | RI | Patches | Tests | Finish | Plan rounds | Gate | Time | Fresh | Cached | Out | Weighted |
|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|
| baseline | 1 | 20261127-204207 | b94a51ca | yes | + + + + + + | 3210/0 | 21 | 14/13/2 | 33 | 17 | 0 | 4 | 5 | 8 | 1 | - | 542 | 164k | 1254k | 59k | 584k |
| baseline | 2 | 20261127-212848 | b94a51ca | yes | + + + + + + | 3210/0 | 22 | 17/28/2 | 66 | 42 | 0 | 7 | 5 | 6 | 2 | - | 611 | 296k | 1783k | 101k | 981k |
| baseline | 3 | 20261127-221433 | b94a51ca | no plan | + x + + + x | 0/0 | 0 | 9/0/0 | 16 | 12 | 0 | 0 | 0 | 2 | 1 | - | 102 | 84k | 299k | 25k | 239k |
| baseline | 4 | 20261127-224807 | b94a51ca | yes | + + + + + + | 3210/0 | 23 | 9/12/2 | 35 | 18 | 0 | 2 | 3 | 5 | 1 | - | 414 | 152k | 804k | 50k | 482k |
| baseline | 5 | 20261127-233134 | b94a51ca | no plan | + x + + + x | 0/0 | 0 | 9/0/0 | 14 | 10 | 0 | 0 | 0 | 2 | 1 | - | 104 | 80k | 321k | 25k | 239k |
| baseline | 6 | 20261128-000337 | b94a51ca | no plan | + x + + + x | 0/0 | 0 | 11/0/0 | 20 | 14 | 0 | 0 | 0 | 1 | 1 | - | 98 | 79k | 372k | 21k | 223k |
| baseline | 7 | 20261128-003722 | b94a51ca | no plan | + x + + + x | 0/0 | 0 | 10/0/0 | 14 | 15 | 0 | 0 | 0 | 2 | 1 | - | 119 | 85k | 315k | 28k | 256k |
| baseline | 8 | 20261128-011146 | b94a51ca | yes | + + + + + + | 3210/0 | 19 | 9/12/3 | 32 | 22 | 0 | 3 | 5 | 5 | 1 | - | 541 | 147k | 782k | 54k | 497k |
| baseline | 9 | 20261128-015626 | b94a51ca | yes | + + + + + + | 3210/0 | 21 | 9/12/2 | 36 | 21 | 0 | 3 | 3 | 4 | 1 | - | 370 | 162k | 846k | 47k | 479k |
| baseline | 10 | 20261129-170556 | a7c30ba1 | no plan | + x + + + x | 0/0 | 0 | 10/0/0 | 16 | 15 | 0 | 0 | 0 | 2 | 1 | - | 107 | 79k | 349k | 26k | 242k |
| baseline | 11 | 20261129-173913 | a7c30ba1 | no plan | + x + + + x | 0/0 | 0 | 11/0/0 | 16 | 17 | 0 | 0 | 0 | 1 | 1 | - | 93 | 80k | 334k | 20k | 216k |
| baseline | 12 | 20261129-182021 | a7c30ba1 | yes | + + + + + + | 3210/0 | 20 | 11/11/2 | 34 | 23 | 0 | 2 | 3 | 4 | 1 | - | 371 | 157k | 853k | 47k | 477k |
| baseline | 13 | 20261129-190238 | a7c30ba1 | yes | + + + + + + | 3210/0 | 20 | 9/12/2 | 35 | 25 | 0 | 4 | 3 | 3 | 1 | - | 365 | 141k | 705k | 39k | 408k |
| baseline | 14 | 20261129-194620 | a7c30ba1 | yes | + + + + + + | 3210/0 | 24 | 11/16/2 | 35 | 34 | 0 | 3 | 5 | 3 | 1 | - | 531 | 160k | 1154k | 45k | 498k |
| baseline | 15 | 20261129-203213 | a7c30ba1 | no plan | + x + + + x | 0/0 | 0 | 11/0/0 | 21 | 20 | 0 | 0 | 0 | 1 | 1 | - | 84 | 82k | 363k | 19k | 212k |
| baseline | 16 | 20261129-210634 | a7c30ba1 | yes | + + + + + + | 3210/0 | 21 | 12/11/2 | 38 | 23 | 0 | 2 | 5 | 5 | 1 | - | 413 | 167k | 1020k | 53k | 537k |
| baseline | 17 | 20261129-215423 | a7c30ba1 | yes | + + + + + + | 3210/0 | 24 | 9/13/2 | 41 | 30 | 0 | 3 | 3 | 3 | 1 | - | 372 | 170k | 877k | 45k | 484k |
| baseline | 18 | 20261129-223621 | a7c30ba1 | yes | + + + + + + | 3210/0 | 21 | 10/12/3 | 38 | 24 | 0 | 2 | 4 | 3 | 1 | - | 512 | 157k | 856k | 47k | 479k |
| baseline | 19 | 20261129-232031 | a7c30ba1 | yes | + + + + + + | 3210/0 | 23 | 9/16/2 | 33 | 23 | 0 | 2 | 3 | 4 | 1 | - | 406 | 143k | 917k | 46k | 463k |
| baseline | 20 | 20261201-005248 | 68bbcfe6 | yes | + + + + + + | 3210/0 | 23 | 10/14/2 | 36 | 21 | 0 | 4 | 3 | 4 | 1 | - | 491 | 160k | 923k | 67k | 589k |
| ri_manager | 1 | 20261127-205912 | b94a51ca | yes | + + + + + + | 3210/0 | 21 | 8/13/4 | 31 | 26 | 4 | 3 | 3 | 4 | 1 | - | 405 | 154k | 782k | 50k | 483k |
| ri_manager | 2 | 20261127-214640 | b94a51ca | yes | + + + + + + | 3210/0 | 21 | 10/10/3 | 29 | 24 | 7 | 1 | 3 | 4 | 1 | - | 374 | 151k | 816k | 46k | 465k |
| ri_manager | 3 | 20261127-221849 | b94a51ca | yes | + + + + + + | 3210/0 | 23 | 10/13/3 | 32 | 27 | 8 | 2 | 3 | 3 | 1 | - | 354 | 141k | 897k | 40k | 433k |
| ri_manager | 4 | 20261127-230230 | b94a51ca | yes | + + + + + + | 3210/0 | 21 | 9/12/2 | 31 | 26 | 8 | 2 | 3 | 3 | 1 | - | 387 | 158k | 841k | 47k | 478k |
| ri_manager | 5 | 20261127-233555 | b94a51ca | yes | + + + + + + | 3210/0 | 22 | 8/15/3 | 33 | 26 | 7 | 2 | 4 | 4 | 1 | - | 410 | 175k | 1188k | 49k | 541k |
| ri_manager | 6 | 20261128-000750 | b94a51ca | yes | + + + + + + | 3210/0 | 21 | 9/12/3 | 25 | 20 | 6 | 3 | 5 | 5 | 1 | - | 433 | 148k | 924k | 50k | 489k |
| ri_manager | 7 | 20261128-004158 | b94a51ca | yes | + + + + + + | 3210/0 | 21 | 6/12/2 | 30 | 20 | 7 | 3 | 3 | 3 | 1 | - | 408 | 134k | 598k | 44k | 414k |
| ri_manager | 8 | 20261128-012809 | b94a51ca | yes | + + + + + + | 3210/0 | 22 | 6/14/2 | 25 | 20 | 9 | 2 | 3 | 3 | 1 | - | 363 | 136k | 785k | 42k | 422k |
| ri_manager | 9 | 20261128-021006 | b94a51ca | yes | + + + + + + | 3210/0 | 22 | 8/10/2 | 29 | 15 | 8 | 2 | 3 | 4 | 1 | - | 376 | 141k | 620k | 48k | 440k |
| ri_manager | 10 | 20261129-171017 | a7c30ba1 | yes | + + + + + + | 3210/0 | 21 | 9/13/3 | 29 | 21 | 7 | 1 | 4 | 4 | 1 | - | 411 | 150k | 925k | 50k | 492k |
| ri_manager | 11 | 20261129-174321 | a7c30ba1 | required bean | + + + + + + | 3208/3 | 22 | 17/17/2 | 39 | 23 | 7 | 3 | 5 | 10 | 2 | - | 694 | 204k | 1131k | 78k | 708k |
| ri_manager | 12 | 20261129-183407 | a7c30ba1 | yes | + + + + + + | 3210/0 | 21 | 9/10/2 | 30 | 18 | 8 | 2 | 3 | 5 | 1 | - | 411 | 145k | 722k | 48k | 459k |
| ri_manager | 13 | 20261129-191611 | a7c30ba1 | yes | + + + + + + | 3210/0 | 21 | 8/9/3 | 31 | 18 | 7 | 2 | 6 | 3 | 1 | - | 420 | 131k | 608k | 40k | 391k |
| ri_manager | 14 | 20261129-200313 | a7c30ba1 | yes | + + + + + + | 3210/0 | 22 | 7/14/2 | 26 | 17 | 7 | 4 | 3 | 4 | 1 | - | 388 | 136k | 806k | 51k | 470k |
| ri_manager | 15 | 20261129-203608 | a7c30ba1 | yes | + + + + + + | 3210/0 | 22 | 8/9/2 | 30 | 18 | 7 | 2 | 4 | 3 | 1 | - | 352 | 136k | 569k | 46k | 423k |
| ri_manager | 16 | 20261129-212044 | a7c30ba1 | yes | + + + + + + | 3210/0 | 20 | 8/16/4 | 27 | 21 | 7 | 3 | 7 | 5 | 1 | - | 595 | 132k | 862k | 48k | 457k |
| ri_manager | 17 | 20261129-220805 | a7c30ba1 | yes | + + + + + + | 3210/0 | 20 | 8/14/2 | 26 | 20 | 5 | 5 | 4 | 5 | 1 | - | 467 | 140k | 842k | 45k | 448k |
| ri_manager | 18 | 20261129-225209 | a7c30ba1 | yes | + + + + + + | 3210/0 | 24 | 8/10/2 | 24 | 20 | 5 | 1 | 3 | 4 | 1 | - | 390 | 143k | 668k | 52k | 470k |
| ri_manager | 19 | 20261129-233447 | a7c30ba1 | yes | + + + + + + | 3210/0 | 19 | 12/18/2 | 36 | 24 | 17 | 7 | 3 | 4 | 1 | - | 395 | 174k | 1581k | 52k | 592k |
| ri_manager | 20 | 20261201-010932 | 68bbcfe6 | yes | + + + + + + | 3210/0 | 19 | 7/21/2 | 25 | 26 | 8 | 7 | 4 | 3 | 1 | - | 481 | 143k | 1128k | 41k | 460k |
| ri_manager+gate | 1 | 20261127-211408 | b94a51ca | yes | + + + + + + | 3210/0 | 21 | 7/15/2 | 33 | 21 | 4 | 2 | 3 | 4 | 1 | 0 | 391 | 156k | 969k | 43k | 467k |
| ri_manager+gate | 2 | 20261127-220025 | b94a51ca | yes | + + + + + + | 3210/0 | 20 | 8/18/2 | 35 | 23 | 6 | 4 | 3 | 4 | 1 | 0 | 400 | 168k | 1261k | 52k | 554k |
| ri_manager+gate | 3 | 20261127-223222 | b94a51ca | yes | + + + + + + | 3210/0 | 20 | 8/14/3 | 24 | 19 | 6 | 3 | 5 | 6 | 1 | 0 | 432 | 147k | 946k | 49k | 488k |
| ri_manager+gate | 4 | 20261127-231626 | b94a51ca | yes | + + + + + + | 3210/0 | 24 | 10/20/2 | 39 | 28 | 10 | 3 | 5 | 4 | 1 | 1 | 415 | 163k | 1430k | 55k | 579k |
| ri_manager+gate | 5 | 20261127-235017 | b94a51ca | yes | + + + + + + | 3210/0 | 21 | 9/12/2 | 28 | 29 | 6 | 4 | 3 | 3 | 1 | 1 | 350 | 128k | 780k | 38k | 396k |
| ri_manager+gate | 6 | 20261128-002327 | b94a51ca | yes | + + + + + + | 3210/0 | 21 | 8/12/2 | 26 | 18 | 8 | 2 | 3 | 5 | 1 | 0 | 386 | 146k | 790k | 47k | 461k |
| ri_manager+gate | 7 | 20261128-005615 | b94a51ca | yes | + + + + + + | 3210/0 | 23 | 11/13/2 | 35 | 27 | 9 | 2 | 3 | 5 | 1 | 0 | 422 | 164k | 1159k | 52k | 538k |
| ri_manager+gate | 8 | 20261128-014139 | b94a51ca | required bean | + + + + + + | 3208/3 | 21 | 8/13/2 | 30 | 16 | 9 | 3 | 4 | 3 | 1 | 1 | 452 | 139k | 812k | 50k | 469k |
| ri_manager+gate | 9 | 20261128-022412 | b94a51ca | yes | + + + + + + | 3210/0 | 21 | 8/13/2 | 33 | 20 | 9 | 2 | 3 | 3 | 1 | 0 | 396 | 141k | 831k | 46k | 454k |
| ri_manager+gate | 10 | 20261129-172430 | a7c30ba1 | yes | + + + + + + | 3210/0 | 22 | 7/12/2 | 30 | 18 | 9 | 3 | 3 | 3 | 1 | 0 | 430 | 137k | 761k | 40k | 412k |
| ri_manager+gate | 11 | 20261129-180422 | a7c30ba1 | yes | + + + + + + | 3210/0 | 21 | 6/18/3 | 30 | 21 | 9 | 5 | 4 | 4 | 1 | 0 | 518 | 130k | 899k | 48k | 458k |
| ri_manager+gate | 12 | 20261129-184826 | a7c30ba1 | yes | + + + + + + | 3210/0 | 21 | 9/12/4 | 33 | 23 | 7 | 1 | 4 | 4 | 1 | 0 | 408 | 155k | 910k | 46k | 477k |
| ri_manager+gate | 13 | 20261129-193040 | a7c30ba1 | yes | + + + + + + | 3210/0 | 21 | 6/15/4 | 26 | 16 | 7 | 13 | 5 | 4 | 1 | 6 | 494 | 126k | 821k | 40k | 408k |
| ri_manager+gate | 14 | 20261129-201718 | a7c30ba1 | yes | + + + + + + | 3210/0 | 23 | 8/11/3 | 30 | 19 | 7 | 3 | 4 | 4 | 1 | 0 | 449 | 129k | 627k | 46k | 419k |
| ri_manager+gate | 15 | 20261129-205042 | a7c30ba1 | yes | + + + + + + | 3210/0 | 20 | 6/15/6 | 24 | 21 | 6 | 6 | 5 | 4 | 1 | 0 | 502 | 135k | 785k | 42k | 425k |
| ri_manager+gate | 16 | 20261129-213806 | a7c30ba1 | yes | + + + + + + | 3210/0 | 22 | 8/21/2 | 29 | 28 | 7 | 6 | 4 | 3 | 1 | 0 | 526 | 140k | 1176k | 48k | 499k |
| ri_manager+gate | 17 | 20261129-222311 | a7c30ba1 | yes | + + + + + + | 3210/0 | 21 | 8/15/2 | 32 | 32 | 7 | 1 | 2 | 4 | 1 | 0 | 346 | 159k | 976k | 51k | 513k |
| ri_manager+gate | 18 | 20261129-230614 | a7c30ba1 | yes | + + + + + + | 3210/0 | 23 | 8/11/2 | 35 | 15 | 5 | 3 | 3 | 3 | 1 | 0 | 401 | 155k | 748k | 44k | 451k |
| ri_manager+gate | 19 | 20261129-234857 | a7c30ba1 | yes | + + + + + + | 3210/0 | 20 | 6/12/2 | 28 | 22 | 6 | 1 | 3 | 4 | 1 | 0 | 364 | 148k | 675k | 42k | 426k |
| ri_manager+gate | 20 | 20261201-012622 | 68bbcfe6 | yes | + + + + + + | 3210/0 | 24 | 8/11/2 | 33 | 21 | 9 | 5 | 3 | 3 | 1 | 0 | 376 | 132k | 665k | 36k | 380k |

## 7. Observations

- **RI raises the solve rate from 70 % to 95-97 %.** Baseline solved 42 of 60, ri_manager 57 of 60, ri_manager+gate 58 of 60. The
  gap appears on all three texts (baseline 15, 14 and 13 of 20 against 19-20 in both RI conditions); unlike Z1 it does not grow as the
  text says less.
- **The gap is almost all "no plan", an output-format failure.** 16 of the 18 unsolved baseline runs ended before any code was
  written: the manager had worked out the plan, `finish` refused it for its format (assumptions as a string instead of a list, a tool
  call written as text, `tests_reaching` without the full class name, a missing tester task), the manager repeated an error, and
  the 100k manager budget ran out (100-113k new tokens). The RI conditions had this twice in 120 runs. The baseline manager reaches
  `finish` with more context behind it (39 reads and 25 searches per solved run against 31 and 22), so there is less budget left for
  a correction. 43 of 60 baseline runs had at least one refused `finish`, against 32 and 31 with RI. This is a Haiku format effect
  on a tight budget; the harness rule discussed in Y-design.md §9c (one correction call outside the budget for a format-only
  refusal) would probably remove most of it. It is not applied, because the harness stays frozen for the series.
- **The real design failure, "required bean", is rare and the same in every condition.** 5 runs (2 baseline, 2 ri_manager, 1 gate):
  catalog injects the new SPI as a required bean, so the module-sliced tests of `adminnotification` and `pushnotification`, which
  start catalog without `socialproof`, cannot load their context. Every hidden property and `ModularityTests` pass in these runs; only
  the full project suite catches the defect. RI does not prevent it, and the gate cannot see it, because it checks module rules, not
  Spring bean wiring.
- **Cost: RI is cheaper per solved run by about 8-10 %.** Weighted mean of the solved runs: baseline 520k, ri_manager 480k, gate
  471k. Fresh input per solved run drops from 165k to about 148k because the RI managers read and search less. The spread inside a
  cell (for example 385k-767k for Y1A baseline) is larger than the gap, so the cost difference is a tendency, not a result on its own.
- **The gate objected 24 times in 14 of 60 gate runs**, each time to an intermediate coder patch: 25 internal accesses across the new
  boundary (20 socialproof -> catalog internals, 5 the other way) and 3 cycles catalog <-> socialproof. The coder corrected it in the same run, never through
  a repair round. 13 of these 14 runs were solved. The gate adds no measurable benefit in the solve rate (58 against 57) and costs
  nothing measurable either.
- **Time** is flat at about 7-7.5 minutes of agent time per solved run in every cell; the evaluation (full suite, hidden tests)
  takes about as long again.
- **Pilot status.** The runs come from a dirty harness tree (the Y1 tasks were not committed yet), so they carry no series. The
  harness code itself was the frozen v2.7.0 code; only the task files, the task-set test and two READMEs were changed.

## Files

- Telemetry: `D:/agentlab/results/telemetry.jsonl` (records with `Setup.Task = Y1?` of the experiments above).
- Per run: `D:/agentlab/results/task-<run id>/` with `trace.jsonl`, `trace.md`, `diff.patch`, `report.json`, `architecture.md`; the copy in `experiments/y-tasks/runs/` holds all but the traces.
- Job copies: `D:/agentlab/runs/pilot-<experiment>-Y1?-direct-<condition>-<rep>/`.
- Task definitions: `benchmark/tasks/notjusttours/Y1{A,B,C}/`; design `benchmark/tasks/notjusttours/Y-design.md`.
