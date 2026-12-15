# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 0 violations |
| 10:52:43 | plan manager | 1 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced |
| 10:55:13 | T1 coder | 8 | gate | move_file | 1.0 s | 0 existed, 0 introduced |
| 10:55:14 | T1 coder | 8 | gate | move_file | 1.0 s | 0 existed, 0 introduced |
| 10:55:15 | T1 coder | 8 | gate | move_file | 1.0 s | 0 existed, 0 introduced |
| 10:55:15 | T1 coder | 8 | gate | move_file | 1.0 s | 0 existed, 0 introduced |
| 10:55:16 | T1 coder | 8 | gate | move_file | 1.0 s | 0 existed, 0 introduced |
| 10:55:17 | T1 coder | 8 | gate | move_file | 1.0 s | 0 existed, 0 introduced |
| 10:55:26 | T1 coder | 9 | gate | apply_patch | 1.0 s | 0 existed, 1 introduced: internal_access: socialproof → catalog |
| 10:55:41 | T1 coder | 10 | gate | apply_patch | 1.0 s | 0 existed, 4 introduced: cyclic edge catalog → socialproof; cyclic edge socialproof → catalog; internal_access: catalog → socialproof; internal_access: socialproof → catalog |
| 10:55:42 | T1 coder | 10 | gate | apply_patch | 1.0 s | 0 existed, 3 introduced: cyclic edge catalog → socialproof; cyclic edge socialproof → catalog; internal_access: catalog → socialproof; removed: internal_access: socialproof → catalog (survived 1 steps) |
| 10:55:51 | T1 coder | 11 | gate | apply_patch | 1.0 s | 0 existed, 3 introduced: cyclic edge catalog → socialproof; cyclic edge socialproof → catalog; internal_access: catalog → socialproof |
| 10:55:53 | T1 coder | 12 | ri_violations | asked | 0.0 s | 0 existed, 3 introduced: cyclic edge catalog → socialproof; cyclic edge socialproof → catalog; internal_access: catalog → socialproof |
| 10:56:44 | T1 coder | 14 | run_tests ModularityTests | asked | 45.5 s | 1 tests, 1 failed |
| 10:56:47 | T1 coder | 15 | gate | apply_patch | 1.1 s | 0 existed, 0 introduced; removed: cyclic edge catalog → socialproof (survived 5 steps); cyclic edge socialproof → catalog (survived 5 steps); internal_access: catalog → socialproof (survived 5 steps) |
| 10:56:47 | T1 coder | 15 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced |
| 10:59:48 | T1 coder | 16 | run_tests ModularityTests | asked | 144.8 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 10:59:52 | T1 coder | 17 | gate | apply_patch | 1.8 s | 0 existed, 0 introduced |
| 11:02:44 | T2 tester | 1 | run_tests ModularityTests | asked | 117.7 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; 4 introduced during the run, 4 removed; architecture tests green; gate agreed |
