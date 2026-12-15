# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 1 violations |
| 03:42:34 | plan manager | 1 | ri_violations | asked | 0.0 s | 6 existed, 0 introduced |
| 03:42:48 | plan manager | 3 | ri_violations | asked | 0.0 s | 6 existed, 0 introduced |
| 03:44:46 | T1 coder | 5 | gate | apply_patch | 1.3 s | 6 existed, 0 introduced |
| 03:44:48 | T1 coder | 5 | gate | apply_patch | 1.5 s | 6 existed, 0 introduced |
| 03:44:49 | T1 coder | 5 | gate | apply_patch | 1.5 s | 6 existed, 0 introduced |
| 03:44:51 | T1 coder | 5 | gate | apply_patch | 1.4 s | 6 existed, 0 introduced |
| 03:44:52 | T1 coder | 5 | gate | apply_patch | 1.5 s | 6 existed, 0 introduced |
| 03:44:54 | T1 coder | 5 | gate | apply_patch | 1.5 s | 6 existed, 0 introduced |
| 03:44:55 | T1 coder | 5 | gate | apply_patch | 1.4 s | 6 existed, 0 introduced |
| 03:44:56 | T1 coder | 5 | gate | apply_patch | 1.4 s | 6 existed, 0 introduced |
| 03:45:04 | T1 coder | 6 | gate | apply_patch | 1.5 s | 0 existed, 0 introduced, 6 resolved |
| 03:48:03 | T1 coder | 7 | run_tests ModularityTests | asked | 140.0 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 03:48:05 | T1 coder | 8 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced, 6 resolved |
| 03:49:26 | T2 tester | 1 | run_tests ModularityTests | asked | 75.6 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; architecture tests green; gate agreed |
