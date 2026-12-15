# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 0 violations |
| 10:05:15 | plan manager | 1 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced |
| 10:07:30 | T1 coder | 5 | gate | move_file | 1.0 s | 0 existed, 0 introduced |
| 10:07:31 | T1 coder | 5 | gate | move_file | 1.0 s | 0 existed, 0 introduced |
| 10:07:32 | T1 coder | 5 | gate | move_file | 1.0 s | 0 existed, 0 introduced |
| 10:07:33 | T1 coder | 5 | gate | move_file | 1.0 s | 0 existed, 0 introduced |
| 10:07:34 | T1 coder | 5 | gate | move_file | 1.0 s | 0 existed, 0 introduced |
| 10:07:35 | T1 coder | 5 | gate | move_file | 1.0 s | 0 existed, 0 introduced |
| 10:07:46 | T1 coder | 6 | gate | apply_patch | 1.0 s | 0 existed, 1 introduced: internal_access: socialproof → catalog |
| 10:08:00 | T1 coder | 7 | gate | apply_patch | 1.0 s | 0 existed, 0 introduced; removed: internal_access: socialproof → catalog (survived 1 steps) |
| 10:08:37 | T1 coder | 8 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced |
| 10:10:40 | T1 coder | 9 | run_tests ModularityTests | asked | 121.6 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 10:11:54 | T2 tester | 1 | run_tests ModularityTests | asked | 68.6 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; 1 introduced during the run, 1 removed; architecture tests green; gate agreed |
