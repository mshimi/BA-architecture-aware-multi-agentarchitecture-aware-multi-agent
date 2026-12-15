# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 0 violations |
| 19:16:15 | plan manager | 1 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced |
| 19:20:58 | T1 coder | 7 | run_tests ModularityTests | asked | 102.0 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 19:22:01 | T2 tester | 1 | run_tests ModularityTests | asked | 48.8 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 19:22:30 | T2 tester | 2 | run_tests ModularityTests | asked | 27.5 s | 1 tests, 0 failed |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; architecture tests green |
