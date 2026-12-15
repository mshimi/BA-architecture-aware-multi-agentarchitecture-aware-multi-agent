# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 0 violations |
| 13:07:40 | plan manager | 3 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced |
| 13:09:47 | T1 coder | 7 | gate | move_file | 1.1 s | 0 existed, 0 introduced |
| 13:09:48 | T1 coder | 7 | gate | move_file | 1.1 s | 0 existed, 0 introduced |
| 13:09:49 | T1 coder | 7 | gate | move_file | 1.1 s | 0 existed, 0 introduced |
| 13:09:50 | T1 coder | 7 | gate | move_file | 1.1 s | 0 existed, 0 introduced |
| 13:09:51 | T1 coder | 7 | gate | move_file | 1.1 s | 0 existed, 0 introduced |
| 13:09:52 | T1 coder | 7 | gate | move_file | 1.1 s | 0 existed, 0 introduced |
| 13:10:03 | T1 coder | 8 | gate | apply_patch | 1.1 s | 0 existed, 1 introduced: internal_access: socialproof → catalog |
| 13:10:12 | T1 coder | 9 | gate | apply_patch | 1.1 s | 0 existed, 1 introduced: internal_access: socialproof → catalog |
| 13:10:22 | T1 coder | 10 | gate | apply_patch | 1.1 s | 0 existed, 0 introduced; removed: internal_access: socialproof → catalog (survived 2 steps) |
| 13:10:31 | T1 coder | 11 | gate | apply_patch | 1.2 s | 0 existed, 0 introduced |
| 13:10:37 | T1 coder | 12 | gate | apply_patch | 1.1 s | 0 existed, 0 introduced |
| 13:11:19 | T1 coder | 14 | gate | apply_patch | 1.2 s | 0 existed, 0 introduced |
| 13:13:05 | T1 coder | 14 | run_tests ModularityTests | asked | 105.9 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 13:14:10 | T2 tester | 1 | run_tests ModularityTests | asked | 55.0 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; 1 introduced during the run, 1 removed; architecture tests green; gate agreed |
