# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 1 violations |
| 03:02:53 | plan manager | 1 | ri_violations | asked | 0.0 s | 6 existed, 0 introduced |
| 03:02:55 | plan manager | 2 | ri_violations | asked | 0.0 s | 6 existed, 0 introduced |
| 03:02:55 | plan manager | 2 | ri_violations | asked | 0.0 s | 6 existed, 0 introduced |
| 03:07:30 | T1 coder | 8 | run_tests ModularityTests | asked | 130.4 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 03:08:47 | T2 tester | 1 | run_tests ModularityTests | asked | 72.3 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; architecture tests green |
