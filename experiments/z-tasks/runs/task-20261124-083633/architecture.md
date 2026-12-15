# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 2 violations |
| 08:37:25 | plan manager | 3 | ri_violations | asked | 0.0 s | 5 existed, 0 introduced |
| 08:37:48 | T1 coder | 2 | gate | apply_patch | 1.3 s | 0 existed, 0 introduced, 5 resolved |
| 08:40:18 | T1 coder | 3 | run_tests ModularityTests | asked | 149.0 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 08:42:26 | T2 tester | 1 | run_tests ModularityTests | asked | 96.5 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; architecture tests green; gate agreed |
