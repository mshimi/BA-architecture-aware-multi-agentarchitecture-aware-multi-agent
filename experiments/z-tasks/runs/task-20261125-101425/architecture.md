# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 2 violations |
| 10:15:00 | plan manager | 1 | ri_violations | asked | 0.0 s | 5 existed, 0 introduced |
| 10:16:06 | T1 coder | 8 | gate | apply_patch | 1.4 s | 5 existed, 0 introduced |
| 10:16:12 | T1 coder | 9 | gate | apply_patch | 1.5 s | 5 existed, 0 introduced |
| 10:16:13 | T1 coder | 9 | gate | apply_patch | 1.6 s | 5 existed, 0 introduced |
| 10:16:19 | T1 coder | 10 | gate | apply_patch | 1.4 s | 0 existed, 0 introduced, 5 resolved |
| 10:19:22 | T1 coder | 11 | run_tests ModularityTests | asked | 142.8 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 10:19:27 | T1 coder | 13 | gate | apply_patch | 1.8 s | 0 existed, 0 introduced, 5 resolved |
| 10:22:15 | T2 tester | 1 | run_tests ModularityTests | asked | 124.2 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 10:22:53 | T2 tester | 3 | run_tests ModularityTests | asked | 30.5 s | 1 tests, 0 failed |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; architecture tests green; gate agreed |
