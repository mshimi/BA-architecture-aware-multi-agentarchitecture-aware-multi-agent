# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 0 violations |
| 22:32:25 | plan manager | 1 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced |
| 22:34:37 | T1 coder | 7 | gate | move_file | 1.0 s | 0 existed, 0 introduced |
| 22:34:38 | T1 coder | 7 | gate | move_file | 1.0 s | 0 existed, 0 introduced |
| 22:34:39 | T1 coder | 7 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 22:34:40 | T1 coder | 7 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 22:34:40 | T1 coder | 7 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 22:34:41 | T1 coder | 7 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 22:34:42 | T1 coder | 7 | gate | move_file | 1.0 s | 0 existed, 0 introduced |
| 22:35:17 | T1 coder | 8 | gate | apply_patch | 1.0 s | 0 existed, 0 introduced |
| 22:35:22 | T1 coder | 9 | gate | apply_patch | 1.0 s | 0 existed, 0 introduced |
| 22:35:55 | T1 coder | 10 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced |
| 22:36:49 | T1 coder | 11 | run_tests ModularityTests | asked | 52.7 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 22:37:00 | T1 coder | 13 | gate | apply_patch | 1.1 s | 0 existed, 0 introduced |
| 22:38:06 | T1 coder | 13 | run_tests ModularityTests | asked | 65.4 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 22:39:03 | T2 tester | 1 | run_tests ModularityTests | asked | 51.4 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 22:39:33 | T2 tester | 2 | run_tests ModularityTests | asked | 28.3 s | 1 tests, 0 failed |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; architecture tests green; gate agreed |
