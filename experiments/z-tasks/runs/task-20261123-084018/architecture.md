# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 2 violations |
| 08:42:31 | T1 coder | 1 | run_tests ModularityTests | asked | 46.8 s | 1 tests, 1 failed |
| 08:45:43 | T1 coder | 6 | run_tests ModularityTests | asked | 129.1 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 08:47:01 | T2 tester | 1 | run_tests ModularityTests | asked | 71.9 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; architecture tests green |
