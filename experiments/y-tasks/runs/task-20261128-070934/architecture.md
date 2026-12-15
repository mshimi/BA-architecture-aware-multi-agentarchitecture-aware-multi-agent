# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 0 violations |
| 07:09:42 | plan manager | 1 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced |
| 07:12:05 | T1 coder | 8 | gate | move_file | 1.4 s | 0 existed, 0 introduced |
| 07:12:06 | T1 coder | 8 | gate | move_file | 1.5 s | 0 existed, 0 introduced |
| 07:12:08 | T1 coder | 8 | gate | move_file | 1.4 s | 0 existed, 0 introduced |
| 07:12:09 | T1 coder | 8 | gate | move_file | 1.4 s | 0 existed, 0 introduced |
| 07:12:11 | T1 coder | 8 | gate | move_file | 1.4 s | 0 existed, 0 introduced |
| 07:12:12 | T1 coder | 8 | gate | move_file | 1.5 s | 0 existed, 0 introduced |
| 07:12:25 | T1 coder | 9 | gate | apply_patch | 1.5 s | 0 existed, 1 introduced: internal_access: socialproof → catalog |
| 07:12:33 | T1 coder | 10 | gate | apply_patch | 1.5 s | 0 existed, 0 introduced; removed: internal_access: socialproof → catalog (survived 1 steps) |
| 07:12:43 | T1 coder | 11 | gate | apply_patch | 1.6 s | 0 existed, 0 introduced |
| 07:13:24 | T1 coder | 12 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced |
| 07:15:43 | T1 coder | 13 | run_tests ModularityTests | asked | 137.4 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 07:17:06 | T2 tester | 1 | run_tests ModularityTests | asked | 75.7 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; 1 introduced during the run, 1 removed; architecture tests green; gate agreed |
