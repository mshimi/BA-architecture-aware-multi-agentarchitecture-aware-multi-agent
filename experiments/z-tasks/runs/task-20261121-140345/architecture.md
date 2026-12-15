# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 1 violations |
| 14:04:20 | plan manager | 1 | ri_violations | asked | 0.0 s | 6 existed, 0 introduced |
| 14:06:06 | T1 coder | 8 | gate | apply_patch | 1.3 s | 6 existed, 0 introduced |
| 14:06:08 | T1 coder | 8 | gate | apply_patch | 1.4 s | 6 existed, 0 introduced |
| 14:06:19 | T1 coder | 9 | gate | apply_patch | 1.4 s | 0 existed, 0 introduced, 6 resolved |
| 14:06:20 | T1 coder | 9 | gate | apply_patch | 1.5 s | 0 existed, 0 introduced, 6 resolved |
| 14:06:22 | T1 coder | 9 | gate | apply_patch | 1.5 s | 0 existed, 0 introduced, 6 resolved |
| 14:09:13 | T1 coder | 10 | run_tests ModularityTests | asked | 131.2 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 14:09:14 | T1 coder | 11 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced, 6 resolved |
| 14:10:29 | T2 tester | 1 | run_tests ModularityTests | asked | 70.4 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; architecture tests green; gate agreed |
