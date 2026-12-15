# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 1 violations |
| 00:11:26 | T1 coder | 1 | run_tests ModularityTests | asked | 45.1 s | 1 tests, 1 failed |
| 00:15:22 | T1 coder | 10 | run_tests ModularityTests | asked | 134.0 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 00:16:41 | T2 tester | 1 | run_tests ModularityTests | asked | 72.7 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; architecture tests green |
