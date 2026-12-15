# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 0 violations |
| 14:37:16 | plan manager | 1 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced |
| 14:39:08 | T1 coder | 6 | gate | move_file | 1.1 s | 0 existed, 0 introduced |
| 14:39:09 | T1 coder | 6 | gate | move_file | 1.0 s | 0 existed, 0 introduced |
| 14:39:10 | T1 coder | 6 | gate | move_file | 1.1 s | 0 existed, 0 introduced |
| 14:39:11 | T1 coder | 6 | gate | move_file | 1.1 s | 0 existed, 0 introduced |
| 14:39:12 | T1 coder | 6 | gate | move_file | 1.1 s | 0 existed, 0 introduced |
| 14:39:13 | T1 coder | 6 | gate | move_file | 1.1 s | 0 existed, 0 introduced |
| 14:40:02 | T1 coder | 8 | gate | apply_patch | 1.1 s | 0 existed, 0 introduced |
| 14:40:41 | T1 coder | 9 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced |
| 14:42:31 | T1 coder | 10 | run_tests ModularityTests | asked | 108.3 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 14:42:44 | T1 coder | 14 | gate | apply_patch | 1.2 s | 0 existed, 0 introduced |
| 14:44:36 | T1 coder | 15 | run_tests ModularityTests | asked | 110.4 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 14:44:37 | T1 coder | 16 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced |
| 14:45:36 | T2 tester | 1 | run_tests ModularityTests | asked | 54.2 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; architecture tests green; gate agreed |
