# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 0 violations |
| 14:05:20 | plan manager | 1 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced |
| 14:07:17 | T1 coder | 7 | gate | move_file | 1.0 s | 0 existed, 0 introduced |
| 14:07:18 | T1 coder | 7 | gate | move_file | 1.0 s | 0 existed, 0 introduced |
| 14:07:19 | T1 coder | 7 | gate | move_file | 1.0 s | 0 existed, 0 introduced |
| 14:07:20 | T1 coder | 7 | gate | move_file | 1.0 s | 0 existed, 0 introduced |
| 14:07:21 | T1 coder | 7 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 14:07:22 | T1 coder | 7 | gate | move_file | 1.0 s | 0 existed, 0 introduced |
| 14:07:38 | T1 coder | 9 | gate | apply_patch | 1.1 s | 0 existed, 1 introduced: internal_access: socialproof → catalog |
| 14:07:50 | T1 coder | 10 | gate | apply_patch | 1.1 s | 0 existed, 0 introduced; removed: internal_access: socialproof → catalog (survived 1 steps) |
| 14:08:33 | T1 coder | 11 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced |
| 14:10:39 | T1 coder | 12 | run_tests ModularityTests | asked | 125.1 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 14:12:01 | T1 coder | 18 | gate | apply_patch | 1.2 s | 0 existed, 0 introduced |
| 14:14:02 | T1 coder | 19 | run_tests ModularityTests | asked | 120.0 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 14:14:03 | T1 coder | 20 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced |
| 14:15:04 | T2 tester | 1 | run_tests ModularityTests | asked | 52.7 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; 1 introduced during the run, 1 removed; architecture tests green; gate agreed |
