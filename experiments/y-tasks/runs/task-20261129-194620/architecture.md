# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 0 violations |
| 19:51:28 | T1 coder | 9 | run_tests ModularityTests | asked | 119.5 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 19:54:02 | T1 coder | 14 | run_tests ModularityTests | asked | 101.6 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 19:55:10 | T2 tester | 1 | run_tests ModularityTests | asked | 59.7 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; architecture tests green |
