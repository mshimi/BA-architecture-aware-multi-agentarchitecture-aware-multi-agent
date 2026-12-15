# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 2 violations |
| 17:04:07 | T1 coder | 1 | run_tests ModularityTests | asked | 56.0 s | 1 tests, 1 failed (mixed run: its time is the whole run's) |
| 17:05:18 | T1 coder | 10 | run_tests ModularityTests | asked | 40.3 s | 1 tests, 1 failed (mixed run: its time is the whole run's) |
| 17:06:21 | T1 coder | 12 | run_tests ModularityTests | asked | 54.8 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 17:08:34 | T1 coder | 16 | run_tests ModularityTests | asked | 128.3 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 17:09:22 | T2 tester | 1 | run_tests ModularityTests | asked | 41.9 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; architecture tests green |
