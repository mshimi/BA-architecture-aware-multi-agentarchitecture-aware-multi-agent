# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 0 violations |
| 12:43:30 | plan manager | 1 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced |
| 12:45:17 | T1 coder | 11 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 12:45:18 | T1 coder | 11 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 12:45:19 | T1 coder | 11 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 12:45:19 | T1 coder | 11 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 12:45:20 | T1 coder | 11 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 12:45:21 | T1 coder | 11 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 12:46:09 | T1 coder | 12 | gate | apply_patch | 0.9 s | 0 existed, 1 introduced: internal_access: catalog → socialproof |
| 12:46:11 | T1 coder | 13 | ri_violations | asked | 0.0 s | 0 existed, 1 introduced: internal_access: catalog → socialproof |
| 12:46:26 | T1 coder | 15 | gate | apply_patch | 0.9 s | 0 existed, 1 introduced: internal_access: catalog → socialproof |
| 12:46:26 | T1 coder | 15 | ri_violations | asked | 0.0 s | 0 existed, 1 introduced: internal_access: catalog → socialproof |
| 12:48:48 | T1 coder | 17 | run_tests ModularityTests | asked | 134.8 s | 1 tests, 1 failed (mixed run: its time is the whole run's) |
| 12:51:09 | T1 coder | 19 | run_tests ModularityTests | asked | 102.4 s | 1 tests, 1 failed (mixed run: its time is the whole run's) |
| 12:51:14 | T1 coder | 20 | gate | apply_patch | 1.0 s | 0 existed, 0 introduced; removed: internal_access: catalog → socialproof (survived 8 steps) |
| 12:53:32 | T1 coder | 21 | run_tests ModularityTests | asked | 104.5 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 12:54:42 | T2 tester | 1 | run_tests ModularityTests | asked | 64.4 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; 1 introduced during the run, 1 removed; architecture tests green; gate agreed |
