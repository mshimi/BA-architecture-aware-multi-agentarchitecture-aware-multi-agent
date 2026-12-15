# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 1 violations |
| 02:28:48 | plan manager | 1 | ri_violations | asked | 0.0 s | 6 existed, 0 introduced |
| 02:29:09 | plan manager | 4 | ri_violations | asked | 0.0 s | 6 existed, 0 introduced |
| 02:30:26 | T1 coder | 4 | gate | apply_patch | 1.4 s | 0 existed, 0 introduced, 6 resolved |
| 02:30:26 | T1 coder | 4 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced, 6 resolved |
| 02:33:16 | T1 coder | 5 | run_tests ModularityTests | asked | 130.6 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 02:33:19 | T1 coder | 6 | gate | apply_patch | 1.5 s | 0 existed, 0 introduced, 6 resolved |
| 02:35:43 | T2 tester | 1 | run_tests ModularityTests | asked | 138.2 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 02:36:15 | T2 tester | 2 | run_tests ModularityTests | asked | 29.7 s | 1 tests, 0 failed |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; architecture tests green; gate agreed |
