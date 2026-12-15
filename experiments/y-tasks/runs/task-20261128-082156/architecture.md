# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 0 violations |
| 08:22:04 | plan manager | 1 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced |
| 08:27:39 | T1 coder | 14 | run_tests ModularityTests | asked | 111.6 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 08:28:46 | T2 tester | 1 | run_tests ModularityTests | asked | 57.5 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 08:29:20 | T2 tester | 3 | run_tests ModularityTests | asked | 31.5 s | 1 tests, 0 failed |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; architecture tests green |
