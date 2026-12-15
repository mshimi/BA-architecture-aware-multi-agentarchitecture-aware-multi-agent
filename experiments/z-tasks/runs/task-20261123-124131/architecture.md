# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 2 violations |
| 12:44:25 | T1 coder | 1 | run_tests ModularityTests | asked | 49.4 s | 1 tests, 1 failed |
| 12:52:14 | T1 coder | 7 | run_tests ModularityTests | asked | 124.4 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 12:53:24 | T2 tester | 1 | run_tests ModularityTests | asked | 63.2 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 12:53:58 | T2 tester | 2 | run_tests ModularityTests | asked | 31.8 s | 1 tests, 0 failed |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; architecture tests green |
