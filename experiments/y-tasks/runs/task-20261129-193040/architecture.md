# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 0 violations |
| 19:30:43 | plan manager | 1 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced |
| 19:32:33 | T1 coder | 5 | gate | move_file | 1.0 s | 0 existed, 0 introduced |
| 19:32:34 | T1 coder | 5 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 19:32:34 | T1 coder | 5 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 19:32:35 | T1 coder | 5 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 19:32:36 | T1 coder | 5 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 19:32:37 | T1 coder | 5 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 19:32:46 | T1 coder | 6 | gate | apply_patch | 0.9 s | 0 existed, 1 introduced: internal_access: socialproof → catalog |
| 19:32:47 | T1 coder | 6 | gate | apply_patch | 0.9 s | 0 existed, 1 introduced: internal_access: socialproof → catalog |
| 19:32:48 | T1 coder | 6 | gate | apply_patch | 0.9 s | 0 existed, 1 introduced: internal_access: socialproof → catalog |
| 19:32:49 | T1 coder | 6 | gate | apply_patch | 0.9 s | 0 existed, 1 introduced: internal_access: socialproof → catalog |
| 19:32:50 | T1 coder | 6 | gate | apply_patch | 0.9 s | 0 existed, 1 introduced: internal_access: socialproof → catalog |
| 19:32:51 | T1 coder | 6 | gate | apply_patch | 0.9 s | 0 existed, 1 introduced: internal_access: socialproof → catalog |
| 19:33:01 | T1 coder | 7 | gate | apply_patch | 0.9 s | 0 existed, 0 introduced; removed: internal_access: socialproof → catalog (survived 1 steps) |
| 19:33:12 | T1 coder | 8 | gate | apply_patch | 0.9 s | 0 existed, 0 introduced |
| 19:33:12 | T1 coder | 8 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced |
| 19:33:20 | T1 coder | 9 | gate | apply_patch | 0.9 s | 0 existed, 0 introduced |
| 19:33:20 | T1 coder | 9 | gate | apply_patch | 0.9 s | 0 existed, 0 introduced |
| 19:33:25 | T1 coder | 10 | gate | apply_patch | 0.9 s | 0 existed, 0 introduced |
| 19:35:41 | T1 coder | 11 | run_tests ModularityTests | asked | 101.4 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 19:35:51 | T1 coder | 14 | gate | apply_patch | 1.1 s | 0 existed, 0 introduced |
| 19:37:29 | T1 coder | 14 | run_tests ModularityTests | asked | 98.3 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 19:38:24 | T2 tester | 1 | run_tests ModularityTests | asked | 48.6 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 19:38:54 | T2 tester | 3 | run_tests ModularityTests | asked | 27.5 s | 1 tests, 0 failed |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; 1 introduced during the run, 1 removed; architecture tests green; gate agreed |
