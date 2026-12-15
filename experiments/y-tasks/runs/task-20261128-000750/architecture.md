# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 0 violations |
| 00:07:53 | plan manager | 1 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced |
| 00:12:23 | T1 coder | 9 | run_tests ModularityTests | asked | 52.4 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 00:13:34 | T1 coder | 11 | run_tests ModularityTests | asked | 65.0 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 00:14:32 | T2 tester | 1 | run_tests ModularityTests | asked | 51.0 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 00:15:03 | T2 tester | 2 | run_tests ModularityTests | asked | 29.0 s | 1 tests, 0 failed |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; architecture tests green |
