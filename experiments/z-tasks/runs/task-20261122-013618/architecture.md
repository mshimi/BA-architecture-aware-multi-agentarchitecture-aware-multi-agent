# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 1 violations |
| 01:36:50 | plan manager | 1 | ri_violations | asked | 0.0 s | 6 existed, 0 introduced |
| 01:39:04 | T1 coder | 4 | gate | move_file | 1.5 s | 6 existed, 0 introduced |
| 01:39:06 | T1 coder | 4 | gate | apply_patch | 1.4 s | 6 existed, 1 introduced: internal_access: review → catalog |
| 01:39:33 | T1 coder | 6 | gate | apply_patch | 1.5 s | 0 existed, 0 introduced, 6 resolved; removed: internal_access: review → catalog (survived 2 steps) |
| 01:42:19 | T1 coder | 7 | run_tests ModularityTests | asked | 125.4 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 01:42:19 | T1 coder | 7 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced, 6 resolved |
| 01:43:30 | T2 tester | 1 | run_tests ModularityTests | asked | 64.3 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; 1 introduced during the run, 1 removed; architecture tests green; gate agreed |
