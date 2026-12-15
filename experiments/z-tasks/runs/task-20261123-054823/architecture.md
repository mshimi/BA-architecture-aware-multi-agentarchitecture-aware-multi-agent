# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 2 violations |
| 05:48:45 | plan manager | 1 | ri_violations | asked | 0.0 s | 5 existed, 0 introduced |
| 05:52:46 | T1 coder | 5 | run_tests ModularityTests | asked | 124.3 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 05:54:04 | T2 tester | 1 | run_tests ModularityTests | asked | 73.7 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 05:54:13 | repair-1 manager | 1 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced, 5 resolved |
| 05:56:06 | T3 coder | 2 | run_tests ModularityTests | asked | 68.0 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 05:57:18 | T4 tester | 1 | run_tests ModularityTests | asked | 69.4 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; architecture tests green |
