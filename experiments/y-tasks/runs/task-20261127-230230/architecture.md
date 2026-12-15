# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 0 violations |
| 23:02:39 | plan manager | 2 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced |
| 23:07:58 | T1 coder | 11 | run_tests ModularityTests | asked | 105.6 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 23:08:56 | T2 tester | 1 | run_tests ModularityTests | asked | 51.7 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; architecture tests green |
