# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 1 violations |
| 16:13:04 | plan manager | 1 | ri_violations | asked | 0.0 s | 6 existed, 0 introduced |
| 16:13:06 | plan manager | 2 | ri_violations | asked | 0.0 s | 6 existed, 0 introduced |
| 16:17:15 | T1 coder | 9 | run_tests ModularityTests | asked | 89.2 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 16:19:49 | T2 tester | 1 | run_tests ModularityTests | asked | 136.9 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; architecture tests green |
