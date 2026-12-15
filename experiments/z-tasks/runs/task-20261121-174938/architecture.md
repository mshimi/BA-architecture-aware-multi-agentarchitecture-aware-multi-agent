# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 1 violations |
| 17:50:10 | plan manager | 1 | ri_violations | asked | 0.0 s | 6 existed, 0 introduced |
| 17:54:32 | T1 coder | 6 | run_tests ModularityTests | asked | 111.6 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 17:55:39 | T2 tester | 1 | run_tests ModularityTests | asked | 61.7 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 17:56:09 | T2 tester | 2 | run_tests ModularityTests | asked | 27.8 s | 1 tests, 0 failed |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; architecture tests green |
