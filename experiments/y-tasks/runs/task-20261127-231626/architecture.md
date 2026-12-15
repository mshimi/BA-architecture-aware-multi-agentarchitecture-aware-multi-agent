# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 0 violations |
| 23:16:31 | plan manager | 1 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced |
| 23:19:31 | T1 coder | 12 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 23:19:32 | T1 coder | 12 | gate | move_file | 1.0 s | 0 existed, 0 introduced |
| 23:19:33 | T1 coder | 12 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 23:19:34 | T1 coder | 12 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 23:19:35 | T1 coder | 12 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 23:19:36 | T1 coder | 12 | gate | move_file | 1.0 s | 0 existed, 0 introduced |
| 23:19:37 | T1 coder | 12 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 23:19:48 | T1 coder | 13 | gate | apply_patch | 1.0 s | 0 existed, 1 introduced: internal_access: socialproof → catalog |
| 23:19:50 | T1 coder | 14 | ri_violations | asked | 0.0 s | 0 existed, 1 introduced: internal_access: socialproof → catalog |
| 23:20:09 | T1 coder | 15 | gate | apply_patch | 1.0 s | 0 existed, 0 introduced; removed: internal_access: socialproof → catalog (survived 2 steps) |
| 23:20:45 | T1 coder | 16 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced |
| 23:21:40 | T1 coder | 17 | run_tests ModularityTests | asked | 53.3 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 23:21:48 | T1 coder | 19 | gate | apply_patch | 1.0 s | 0 existed, 0 introduced |
| 23:23:21 | T2 tester | 1 | run_tests ModularityTests | asked | 52.5 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; 1 introduced during the run, 1 removed; architecture tests green; gate agreed |
