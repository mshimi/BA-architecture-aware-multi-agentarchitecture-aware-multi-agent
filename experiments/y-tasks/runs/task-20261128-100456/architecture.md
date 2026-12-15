# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 0 violations |
| 10:07:28 | T1 coder | 6 | gate | move_file | 1.3 s | 0 existed, 0 introduced |
| 10:07:29 | T1 coder | 6 | gate | move_file | 1.5 s | 0 existed, 0 introduced |
| 10:07:31 | T1 coder | 6 | gate | move_file | 1.6 s | 0 existed, 0 introduced |
| 10:07:32 | T1 coder | 6 | gate | move_file | 1.5 s | 0 existed, 0 introduced |
| 10:07:34 | T1 coder | 6 | gate | move_file | 1.4 s | 0 existed, 0 introduced |
| 10:07:35 | T1 coder | 6 | gate | move_file | 1.5 s | 0 existed, 0 introduced |
| 10:08:17 | T1 coder | 8 | gate | apply_patch | 1.5 s | 0 existed, 1 introduced: internal_access: socialproof → catalog |
| 10:08:29 | T1 coder | 9 | gate | apply_patch | 1.5 s | 0 existed, 0 introduced; removed: internal_access: socialproof → catalog (survived 1 steps) |
| 10:08:38 | T1 coder | 10 | gate | apply_patch | 1.6 s | 0 existed, 0 introduced |
| 10:09:19 | T1 coder | 11 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced |
| 10:11:32 | T1 coder | 12 | run_tests ModularityTests | asked | 131.4 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 10:12:40 | T2 tester | 1 | run_tests ModularityTests | asked | 62.7 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; 1 introduced during the run, 1 removed; architecture tests green; gate agreed |
