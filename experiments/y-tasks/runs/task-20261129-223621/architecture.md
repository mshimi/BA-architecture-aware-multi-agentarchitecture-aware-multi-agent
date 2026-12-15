# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 0 violations |
| 22:41:52 | T1 coder | 9 | run_tests ModularityTests | asked | 117.3 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 22:43:39 | T1 coder | 11 | run_tests ModularityTests | asked | 99.0 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 22:44:50 | T2 tester | 1 | run_tests ModularityTests | asked | 64.5 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; architecture tests green |
