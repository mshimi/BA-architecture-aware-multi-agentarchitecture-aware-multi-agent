# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 1 violations |
| 03:18:47 | plan manager | 1 | ri_violations | asked | 0.0 s | 6 existed, 0 introduced |
| 03:20:35 | T1 coder | 5 | gate | apply_patch | 1.4 s | 0 existed, 0 introduced, 6 resolved |
| 03:23:21 | T1 coder | 6 | run_tests ModularityTests | asked | 128.2 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 03:23:56 | T1 coder | 11 | gate | apply_patch | 1.5 s | 0 existed, 0 introduced, 6 resolved |
| 03:26:08 | T1 coder | 11 | run_tests ModularityTests | asked | 131.9 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 03:27:25 | T2 tester | 1 | run_tests ModularityTests | asked | 70.9 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; architecture tests green; gate agreed |
