# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 1 violations |
| 15:47:37 | plan manager | 1 | ri_violations | asked | 0.0 s | 6 existed, 0 introduced |
| 15:47:59 | plan manager | 5 | ri_violations | asked | 0.0 s | 6 existed, 0 introduced |
| 15:49:44 | T1 coder | 5 | gate | apply_patch | 1.3 s | 6 existed, 0 introduced |
| 15:49:45 | T1 coder | 5 | gate | apply_patch | 1.4 s | 6 existed, 0 introduced |
| 15:49:46 | T1 coder | 5 | gate | apply_patch | 1.4 s | 6 existed, 0 introduced |
| 15:49:48 | T1 coder | 5 | gate | apply_patch | 1.5 s | 0 existed, 0 introduced, 6 resolved |
| 15:49:49 | T1 coder | 5 | gate | apply_patch | 1.5 s | 0 existed, 0 introduced, 6 resolved |
| 15:52:42 | T1 coder | 6 | run_tests ModularityTests | asked | 130.3 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 15:52:43 | T1 coder | 7 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced, 6 resolved |
| 15:54:03 | T2 tester | 1 | run_tests ModularityTests | asked | 74.6 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; architecture tests green; gate agreed |
