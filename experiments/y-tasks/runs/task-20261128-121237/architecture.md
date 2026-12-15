# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 0 violations |
| 12:17:43 | T1 coder | 11 | run_tests ModularityTests | asked | 120.2 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 12:18:57 | T1 coder | 13 | run_tests ModularityTests | asked | 68.2 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 12:21:39 | T2 tester | 1 | run_tests ModularityTests | asked | 110.2 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; architecture tests green |
