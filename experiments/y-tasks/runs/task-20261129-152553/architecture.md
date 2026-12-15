# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 0 violations |
| 15:25:59 | plan manager | 1 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced |
| 15:28:08 | T1 coder | 9 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 15:28:09 | T1 coder | 9 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 15:28:10 | T1 coder | 9 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 15:28:11 | T1 coder | 9 | gate | move_file | 1.1 s | 0 existed, 0 introduced |
| 15:28:12 | T1 coder | 9 | gate | move_file | 1.1 s | 0 existed, 0 introduced |
| 15:28:13 | T1 coder | 9 | gate | move_file | 1.1 s | 0 existed, 0 introduced |
| 15:28:24 | T1 coder | 10 | gate | apply_patch | 0.9 s | 0 existed, 1 introduced: internal_access: socialproof → catalog |
| 15:28:43 | T1 coder | 12 | gate | apply_patch | 0.9 s | 0 existed, 0 introduced; removed: internal_access: socialproof → catalog (survived 2 steps) |
| 15:28:48 | T1 coder | 13 | gate | apply_patch | 0.9 s | 0 existed, 0 introduced |
| 15:31:04 | T1 coder | 14 | run_tests ModularityTests | asked | 102.2 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 15:31:59 | T2 tester | 1 | run_tests ModularityTests | asked | 47.6 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; 1 introduced during the run, 1 removed; architecture tests green; gate agreed |
