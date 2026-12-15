# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 2 violations |
| 10:50:39 | plan manager | 1 | ri_violations | asked | 0.0 s | 5 existed, 0 introduced |
| 10:51:33 | T1 coder | 3 | gate | apply_patch | 1.5 s | 0 existed, 0 introduced, 5 resolved |
| 10:54:21 | T1 coder | 4 | run_tests ModularityTests | asked | 130.1 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 10:54:22 | T1 coder | 5 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced, 5 resolved |
| 10:55:39 | T2 tester | 1 | run_tests ModularityTests | asked | 72.2 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; architecture tests green; gate agreed |
