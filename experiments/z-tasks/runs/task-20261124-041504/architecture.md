# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 1 violations |
| 04:15:26 | plan manager | 1 | ri_violations | asked | 0.0 s | 6 existed, 0 introduced |
| 04:16:03 | plan manager | 6 | ri_violations | asked | 0.0 s | 6 existed, 0 introduced |
| 04:20:13 | T1 coder | 7 | run_tests ModularityTests | asked | 134.4 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 04:21:28 | T2 tester | 1 | run_tests ModularityTests | asked | 69.7 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 04:21:59 | T2 tester | 2 | run_tests ModularityTests | asked | 30.2 s | 1 tests, 0 failed |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; architecture tests green |
