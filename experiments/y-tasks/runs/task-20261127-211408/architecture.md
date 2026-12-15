# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 0 violations |
| 21:14:11 | plan manager | 1 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced |
| 21:16:33 | T1 coder | 9 | gate | move_file | 1.1 s | 0 existed, 0 introduced |
| 21:16:34 | T1 coder | 9 | gate | move_file | 1.0 s | 0 existed, 0 introduced |
| 21:16:35 | T1 coder | 9 | gate | move_file | 1.1 s | 0 existed, 0 introduced |
| 21:16:36 | T1 coder | 9 | gate | move_file | 1.1 s | 0 existed, 0 introduced |
| 21:16:37 | T1 coder | 9 | gate | move_file | 1.1 s | 0 existed, 0 introduced |
| 21:16:38 | T1 coder | 9 | gate | move_file | 1.1 s | 0 existed, 0 introduced |
| 21:16:41 | T1 coder | 10 | gate | apply_patch | 1.1 s | 0 existed, 0 introduced |
| 21:17:04 | T1 coder | 11 | gate | delete_file | 1.1 s | 0 existed, 0 introduced |
| 21:17:05 | T1 coder | 11 | gate | apply_patch | 1.1 s | 0 existed, 0 introduced |
| 21:19:35 | T1 coder | 13 | run_tests ModularityTests | asked | 110.4 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 21:20:38 | T2 tester | 1 | run_tests ModularityTests | asked | 54.6 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; architecture tests green; gate agreed |
