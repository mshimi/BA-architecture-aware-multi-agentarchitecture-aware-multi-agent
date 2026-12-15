# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 1 violations |
| 04:34:27 | plan manager | 1 | ri_violations | asked | 0.0 s | 6 existed, 0 introduced |
| 04:34:32 | plan manager | 3 | ri_violations | asked | 0.0 s | 6 existed, 0 introduced |
| 04:36:25 | T1 coder | 7 | gate | apply_patch | 1.4 s | 6 existed, 0 introduced |
| 04:36:27 | T1 coder | 7 | gate | apply_patch | 1.4 s | 6 existed, 0 introduced |
| 04:36:28 | T1 coder | 7 | gate | apply_patch | 1.4 s | 0 existed, 0 introduced, 6 resolved |
| 04:36:29 | T1 coder | 7 | gate | apply_patch | 1.5 s | 0 existed, 0 introduced, 6 resolved |
| 04:39:31 | T1 coder | 8 | run_tests ModularityTests | asked | 141.6 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 04:39:32 | T1 coder | 9 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced, 6 resolved |
| 04:40:47 | T2 tester | 1 | run_tests ModularityTests | asked | 71.2 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; architecture tests green; gate agreed |
