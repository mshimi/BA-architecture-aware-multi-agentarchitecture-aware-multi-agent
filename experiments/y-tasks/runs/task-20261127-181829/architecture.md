# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 0 violations |
| 18:18:36 | plan manager | 1 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced |
| 18:20:30 | T1 coder | 7 | gate | apply_patch | 1.1 s | 0 existed, 0 introduced |
| 18:20:35 | T1 coder | 8 | gate | move_file | 1.1 s | 0 existed, 0 introduced |
| 18:20:36 | T1 coder | 8 | gate | move_file | 1.2 s | 0 existed, 0 introduced |
| 18:20:38 | T1 coder | 8 | gate | move_file | 1.1 s | 0 existed, 0 introduced |
| 18:20:39 | T1 coder | 8 | gate | move_file | 1.1 s | 0 existed, 0 introduced |
| 18:20:40 | T1 coder | 8 | gate | move_file | 1.1 s | 0 existed, 0 introduced |
| 18:20:41 | T1 coder | 8 | gate | move_file | 1.1 s | 0 existed, 0 introduced |
| 18:20:52 | T1 coder | 9 | gate | apply_patch | 1.1 s | 0 existed, 0 introduced |
| 18:20:58 | T1 coder | 10 | gate | apply_patch | 1.1 s | 0 existed, 0 introduced |
| 18:23:29 | T1 coder | 11 | run_tests ModularityTests | asked | 109.3 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 18:23:40 | T1 coder | 14 | gate | apply_patch | 1.3 s | 0 existed, 0 introduced |
| 18:25:32 | T1 coder | 14 | run_tests ModularityTests | asked | 111.2 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 18:26:32 | T2 tester | 1 | run_tests ModularityTests | asked | 54.3 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 18:27:05 | T2 tester | 2 | run_tests ModularityTests | asked | 30.6 s | 1 tests, 0 failed |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; architecture tests green; gate agreed |
