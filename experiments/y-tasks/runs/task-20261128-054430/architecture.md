# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 0 violations |
| 05:44:38 | plan manager | 1 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced |
| 05:47:03 | T1 coder | 11 | gate | move_file | 1.3 s | 0 existed, 0 introduced |
| 05:47:04 | T1 coder | 11 | gate | move_file | 1.4 s | 0 existed, 0 introduced |
| 05:47:06 | T1 coder | 11 | gate | move_file | 1.5 s | 0 existed, 0 introduced |
| 05:47:07 | T1 coder | 11 | gate | move_file | 1.6 s | 0 existed, 0 introduced |
| 05:47:09 | T1 coder | 11 | gate | move_file | 1.5 s | 0 existed, 0 introduced |
| 05:47:10 | T1 coder | 11 | gate | move_file | 1.5 s | 0 existed, 0 introduced |
| 05:47:53 | T1 coder | 12 | gate | apply_patch | 1.5 s | 0 existed, 0 introduced |
| 05:50:30 | T1 coder | 14 | run_tests ModularityTests | asked | 113.1 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 05:50:31 | T1 coder | 15 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced |
| 05:51:33 | T2 tester | 1 | run_tests ModularityTests | asked | 56.1 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 05:52:07 | T2 tester | 2 | run_tests ModularityTests | asked | 31.9 s | 1 tests, 0 failed |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; architecture tests green; gate agreed |
