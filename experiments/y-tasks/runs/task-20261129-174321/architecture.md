# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 0 violations |
| 17:43:32 | plan manager | 2 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced |
| 17:49:52 | T1 coder | 10 | run_tests ModularityTests | asked | 127.9 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 17:53:10 | T1 coder | 5 | run_tests ModularityTests | asked | 101.3 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 17:54:55 | T2 tester | 1 | run_tests ModularityTests | asked | 101.0 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; architecture tests green |
