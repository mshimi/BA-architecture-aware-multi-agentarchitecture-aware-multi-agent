# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 0 violations |
| 14:37:13 | plan manager | 1 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced |
| 14:41:57 | T1 coder | 8 | run_tests ModularityTests | asked | 99.8 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 14:42:51 | T2 tester | 1 | run_tests ModularityTests | asked | 48.6 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 14:43:21 | T2 tester | 2 | run_tests ModularityTests | asked | 27.9 s | 1 tests, 0 failed |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; architecture tests green |
