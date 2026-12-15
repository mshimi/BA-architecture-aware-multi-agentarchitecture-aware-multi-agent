# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 2 violations |
| 07:39:36 | plan manager | 1 | ri_violations | asked | 0.0 s | 5 existed, 0 introduced |
| 07:39:38 | plan manager | 2 | ri_violations | asked | 0.0 s | 5 existed, 0 introduced |
| 07:40:35 | T1 coder | 3 | gate | apply_patch | 1.4 s | 0 existed, 0 introduced, 5 resolved |
| 07:43:19 | T1 coder | 4 | run_tests ModularityTests | asked | 127.2 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 07:44:37 | T2 tester | 1 | run_tests ModularityTests | asked | 73.6 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; architecture tests green; gate agreed |
