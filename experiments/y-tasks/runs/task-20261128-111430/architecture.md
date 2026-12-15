# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 0 violations |
| 11:14:36 | plan manager | 1 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced |
| 11:16:35 | T1 coder | 6 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 11:16:36 | T1 coder | 6 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 11:16:36 | T1 coder | 6 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 11:16:37 | T1 coder | 6 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 11:16:38 | T1 coder | 6 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 11:16:39 | T1 coder | 6 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 11:16:40 | T1 coder | 6 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 11:17:20 | T1 coder | 8 | gate | apply_patch | 1.0 s | 0 existed, 1 introduced: internal_access: socialproof → catalog |
| 11:17:37 | T1 coder | 9 | gate | apply_patch | 0.9 s | 0 existed, 0 introduced; removed: internal_access: socialproof → catalog (survived 1 steps) |
| 11:17:40 | T1 coder | 10 | gate | apply_patch | 0.9 s | 0 existed, 0 introduced |
| 11:18:13 | T1 coder | 10 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced |
| 11:19:08 | T1 coder | 11 | run_tests ModularityTests | asked | 53.0 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 11:20:07 | T2 tester | 1 | run_tests ModularityTests | asked | 51.6 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; 1 introduced during the run, 1 removed; architecture tests green; gate agreed |
