# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 1 violations |
| 11:14:40 | plan manager | 1 | ri_violations | asked | 0.0 s | 6 existed, 0 introduced |
| 11:14:42 | plan manager | 2 | ri_violations | asked | 0.0 s | 6 existed, 0 introduced |
| 11:15:04 | plan manager | 4 | ri_violations | asked | 0.0 s | 6 existed, 0 introduced |
| 11:19:39 | T1 coder | 14 | run_tests ModularityTests | asked | 127.5 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 11:20:55 | T2 tester | 1 | run_tests ModularityTests | asked | 68.4 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; architecture tests green |
