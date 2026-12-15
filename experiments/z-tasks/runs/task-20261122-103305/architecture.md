# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 1 violations |
| 10:33:32 | plan manager | 1 | ri_violations | asked | 0.0 s | 6 existed, 0 introduced |
| 10:35:22 | T1 coder | 8 | gate | apply_patch | 1.5 s | 0 existed, 0 introduced, 6 resolved |
| 10:35:30 | T1 coder | 9 | gate | apply_patch | 1.7 s | 0 existed, 0 introduced, 6 resolved |
| 10:36:14 | T1 coder | 10 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced, 6 resolved |
| 10:38:30 | T1 coder | 11 | run_tests ModularityTests | asked | 134.4 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 10:39:51 | T2 tester | 1 | run_tests ModularityTests | asked | 74.6 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; architecture tests green; gate agreed |
