# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 1 violations |
| 05:09:15 | plan manager | 1 | ri_violations | asked | 0.0 s | 6 existed, 0 introduced |
| 05:11:11 | T1 coder | 7 | gate | apply_patch | 1.3 s | 0 existed, 0 introduced, 6 resolved |
| 05:14:04 | T1 coder | 8 | run_tests ModularityTests | asked | 132.4 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 05:15:22 | T2 tester | 1 | run_tests ModularityTests | asked | 72.7 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 05:15:55 | T2 tester | 2 | run_tests ModularityTests | asked | 31.0 s | 1 tests, 0 failed |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; architecture tests green; gate agreed |
