# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 2 violations |
| 18:14:52 | plan manager | 1 | ri_violations | asked | 0.0 s | 5 existed, 0 introduced |
| 18:15:53 | T1 coder | 2 | gate | apply_patch | 0.9 s | 0 existed, 0 introduced, 5 resolved |
| 18:18:24 | T1 coder | 3 | run_tests ModularityTests | asked | 118.3 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 18:19:35 | T2 tester | 1 | run_tests ModularityTests | asked | 66.7 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; architecture tests green; gate agreed |
