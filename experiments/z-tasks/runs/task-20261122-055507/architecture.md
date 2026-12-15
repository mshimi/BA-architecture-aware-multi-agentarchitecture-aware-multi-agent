# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 1 violations |
| 05:55:41 | plan manager | 1 | ri_violations | asked | 0.0 s | 6 existed, 0 introduced |
| 05:55:44 | plan manager | 2 | ri_violations | asked | 0.0 s | 6 existed, 0 introduced |
| 05:57:06 | T1 coder | 3 | ri_violations | asked | 0.0 s | 6 existed, 0 introduced |
| 05:57:33 | T1 coder | 5 | gate | apply_patch | 1.4 s | 0 existed, 0 introduced, 6 resolved |
| 06:00:02 | T1 coder | 6 | run_tests ModularityTests | asked | 111.0 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 06:00:03 | T1 coder | 7 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced, 6 resolved |
| 06:01:02 | T2 tester | 1 | run_tests ModularityTests | asked | 53.8 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; architecture tests green; gate agreed |
