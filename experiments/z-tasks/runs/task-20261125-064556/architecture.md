# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 1 violations |
| 06:48:19 | T1 coder | 1 | run_tests ModularityTests | asked | 50.0 s | 1 tests, 1 failed |
| 06:55:44 | T1 coder | 7 | run_tests ModularityTests | asked | 152.8 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 06:56:29 | T2 tester | 1 | run_tests ModularityTests | asked | 37.9 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; architecture tests green |
