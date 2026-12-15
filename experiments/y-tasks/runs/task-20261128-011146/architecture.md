# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 0 violations |
| 01:17:30 | T1 coder | 8 | run_tests ModularityTests | asked | 114.4 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 01:19:21 | T1 coder | 11 | run_tests ModularityTests | asked | 101.7 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 01:20:17 | T2 tester | 1 | run_tests ModularityTests | asked | 49.3 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 01:20:47 | T2 tester | 2 | run_tests ModularityTests | asked | 28.1 s | 1 tests, 0 failed |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; architecture tests green |
