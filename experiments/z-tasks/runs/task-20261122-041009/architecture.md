# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 1 violations |
| 04:10:38 | plan manager | 1 | ri_violations | asked | 0.0 s | 6 existed, 0 introduced |
| 04:12:34 | T1 coder | 6 | gate | apply_patch | 1.3 s | 0 existed, 0 introduced, 6 resolved |
| 04:15:21 | T1 coder | 7 | run_tests ModularityTests | asked | 128.9 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 04:16:48 | T2 tester | 1 | run_tests ModularityTests | asked | 74.2 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 04:16:54 | repair-1 manager | 1 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced, 6 resolved |
| 04:17:17 | T1 coder | 4 | gate | apply_patch | 1.5 s | 0 existed, 0 introduced, 6 resolved |
| 04:18:52 | T1 coder | 5 | run_tests ModularityTests | asked | 71.4 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 04:20:07 | T2 tester | 1 | run_tests ModularityTests | asked | 71.5 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; architecture tests green; gate agreed |
