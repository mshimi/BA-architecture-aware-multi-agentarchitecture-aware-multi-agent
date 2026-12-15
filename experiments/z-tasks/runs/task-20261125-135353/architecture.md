# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 2 violations |
| 13:56:10 | T1 coder | 1 | run_tests ModularityTests | asked | 47.1 s | 1 tests, 1 failed |
| 13:59:58 | T1 coder | 6 | run_tests ModularityTests | asked | 132.8 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 14:01:16 | T2 tester | 1 | run_tests ModularityTests | asked | 74.0 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; architecture tests green |
