# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 0 violations |
| 18:02:50 | plan manager | 1 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced |
| 18:09:14 | T1 coder | 12 | run_tests ModularityTests | asked | 124.5 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 18:10:29 | T2 tester | 1 | run_tests ModularityTests | asked | 67.6 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; architecture tests green |
