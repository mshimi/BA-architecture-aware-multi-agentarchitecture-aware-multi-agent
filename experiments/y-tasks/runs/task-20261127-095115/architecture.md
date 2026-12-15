# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 0 violations |
| 09:51:22 | plan manager | 1 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced |
| 09:55:47 | T1 coder | 11 | run_tests ModularityTests | asked | 54.2 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 09:56:46 | T2 tester | 1 | run_tests ModularityTests | asked | 53.0 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; architecture tests green |
