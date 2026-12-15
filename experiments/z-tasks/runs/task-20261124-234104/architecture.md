# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 1 violations |
| 23:41:53 | plan manager | 1 | ri_violations | asked | 0.0 s | 6 existed, 0 introduced |
| 23:43:46 | T1 coder | 5 | gate | apply_patch | 1.5 s | 0 existed, 0 introduced, 6 resolved |
| 23:46:48 | T1 coder | 7 | run_tests ModularityTests | asked | 139.3 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 23:46:49 | T1 coder | 8 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced, 6 resolved |
| 23:48:13 | T2 tester | 1 | run_tests ModularityTests | asked | 77.9 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; architecture tests green; gate agreed |
