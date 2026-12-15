# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 0 violations |
| 16:59:36 | plan manager | 1 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced |
| 17:01:31 | T1 coder | 6 | gate | move_file | 1.0 s | 0 existed, 0 introduced |
| 17:01:32 | T1 coder | 6 | gate | move_file | 1.0 s | 0 existed, 0 introduced |
| 17:01:33 | T1 coder | 6 | gate | move_file | 1.0 s | 0 existed, 0 introduced |
| 17:01:34 | T1 coder | 6 | gate | move_file | 1.0 s | 0 existed, 0 introduced |
| 17:01:35 | T1 coder | 6 | gate | move_file | 1.0 s | 0 existed, 0 introduced |
| 17:01:36 | T1 coder | 6 | gate | move_file | 1.0 s | 0 existed, 0 introduced |
| 17:01:44 | T1 coder | 7 | gate | apply_patch | 1.0 s | 0 existed, 0 introduced |
| 17:01:53 | T1 coder | 8 | gate | apply_patch | 1.0 s | 0 existed, 1 introduced: internal_access: socialproof → catalog |
| 17:02:06 | T1 coder | 9 | gate | apply_patch | 1.0 s | 0 existed, 0 introduced; removed: internal_access: socialproof → catalog (survived 1 steps) |
| 17:02:16 | T1 coder | 10 | gate | apply_patch | 1.0 s | 0 existed, 0 introduced |
| 17:02:53 | T1 coder | 11 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced |
| 17:04:38 | T1 coder | 12 | run_tests ModularityTests | asked | 103.9 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 17:05:38 | T2 tester | 1 | run_tests ModularityTests | asked | 49.9 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; 1 introduced during the run, 1 removed; architecture tests green; gate agreed |
