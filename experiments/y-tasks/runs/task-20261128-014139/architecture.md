# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 0 violations |
| 01:41:43 | plan manager | 1 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced |
| 01:44:01 | T1 coder | 6 | gate | move_file | 1.0 s | 0 existed, 0 introduced |
| 01:44:02 | T1 coder | 6 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 01:44:03 | T1 coder | 6 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 01:44:04 | T1 coder | 6 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 01:44:05 | T1 coder | 6 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 01:44:06 | T1 coder | 6 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 01:44:53 | T1 coder | 7 | gate | apply_patch | 0.9 s | 0 existed, 1 introduced: internal_access: socialproof → catalog |
| 01:44:54 | T1 coder | 7 | gate | apply_patch | 1.0 s | 0 existed, 0 introduced; removed: internal_access: socialproof → catalog (survived 0 steps) |
| 01:44:57 | T1 coder | 8 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced |
| 01:45:32 | T1 coder | 10 | gate | apply_patch | 1.1 s | 0 existed, 0 introduced |
| 01:47:54 | T1 coder | 11 | run_tests ModularityTests | asked | 121.3 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 01:49:10 | T2 tester | 1 | run_tests ModularityTests | asked | 67.4 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; 1 introduced during the run, 1 removed; architecture tests green; gate agreed |
