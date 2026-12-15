# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 0 violations |
| 23:50:21 | plan manager | 1 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced |
| 23:52:20 | T1 coder | 6 | gate | move_file | 1.0 s | 0 existed, 0 introduced |
| 23:52:21 | T1 coder | 6 | gate | move_file | 1.0 s | 0 existed, 0 introduced |
| 23:52:22 | T1 coder | 6 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 23:52:23 | T1 coder | 6 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 23:52:24 | T1 coder | 6 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 23:52:25 | T1 coder | 6 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 23:52:42 | T1 coder | 7 | gate | apply_patch | 1.0 s | 0 existed, 1 introduced: internal_access: socialproof → catalog |
| 23:52:43 | T1 coder | 7 | gate | apply_patch | 0.9 s | 0 existed, 0 introduced; removed: internal_access: socialproof → catalog (survived 0 steps) |
| 23:52:45 | T1 coder | 8 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced |
| 23:52:56 | T1 coder | 10 | gate | apply_patch | 1.0 s | 0 existed, 0 introduced |
| 23:55:11 | T1 coder | 11 | run_tests ModularityTests | asked | 102.2 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 23:56:07 | T2 tester | 1 | run_tests ModularityTests | asked | 48.9 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; 1 introduced during the run, 1 removed; architecture tests green; gate agreed |
