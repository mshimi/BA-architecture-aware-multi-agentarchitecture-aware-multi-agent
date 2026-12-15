# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 0 violations |
| 19:24:42 | plan manager | 1 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced |
| 19:29:32 | T1 coder | 9 | run_tests ModularityTests | asked | 107.9 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 19:30:40 | T2 tester | 1 | run_tests ModularityTests | asked | 53.7 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 19:31:39 | T2 tester | 3 | run_tests ModularityTests | asked | 55.6 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 19:32:13 | T2 tester | 5 | run_tests ModularityTests | asked | 31.2 s | 1 tests, 0 failed |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; architecture tests green |
