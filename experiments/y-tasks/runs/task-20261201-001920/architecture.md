# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 0 violations |
| 00:19:24 | plan manager | 1 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced |
| 00:25:06 | T1 coder | 13 | run_tests ModularityTests | asked | 119.8 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 00:27:26 | T1 coder | 16 | run_tests ModularityTests | asked | 125.6 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 00:28:27 | T2 tester | 1 | run_tests ModularityTests | asked | 52.3 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; architecture tests green |
