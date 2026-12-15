# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 1 violations |
| 01:56:18 | T1 coder | 5 | run_tests ModularityTests | asked | 45.5 s | 1 tests, 1 failed |
| 01:59:36 | T1 coder | 8 | run_tests ModularityTests | asked | 131.4 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 02:00:52 | T2 tester | 1 | run_tests ModularityTests | asked | 70.2 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; architecture tests green |
