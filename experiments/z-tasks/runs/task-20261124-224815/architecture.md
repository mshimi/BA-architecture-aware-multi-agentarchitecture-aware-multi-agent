# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 1 violations |
| 22:48:50 | plan manager | 1 | ri_violations | asked | 0.0 s | 6 existed, 0 introduced |
| 22:50:49 | T1 coder | 8 | gate | apply_patch | 1.4 s | 6 existed, 0 introduced |
| 22:51:29 | T1 coder | 12 | gate | apply_patch | 1.4 s | 0 existed, 0 introduced, 6 resolved |
| 22:54:23 | T1 coder | 14 | run_tests ModularityTests | asked | 133.7 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 22:55:59 | T2 tester | 1 | run_tests ModularityTests | asked | 89.8 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; architecture tests green; gate agreed |
