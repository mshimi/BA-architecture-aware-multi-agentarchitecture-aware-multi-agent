# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 0 violations |
| 13:20:53 | plan manager | 1 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced |
| 13:23:01 | T1 coder | 6 | gate | move_file | 1.0 s | 0 existed, 0 introduced |
| 13:23:02 | T1 coder | 6 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 13:23:03 | T1 coder | 6 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 13:23:04 | T1 coder | 6 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 13:23:05 | T1 coder | 6 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 13:23:06 | T1 coder | 6 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 13:23:07 | T1 coder | 6 | gate | apply_patch | 0.9 s | 0 existed, 0 introduced |
| 13:23:33 | T1 coder | 8 | gate | apply_patch | 0.9 s | 0 existed, 0 introduced |
| 13:24:08 | T1 coder | 9 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced |
| 13:25:55 | T1 coder | 10 | run_tests ModularityTests | asked | 105.8 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 13:26:05 | T1 coder | 13 | gate | apply_patch | 1.1 s | 0 existed, 0 introduced |
| 13:27:44 | T1 coder | 13 | run_tests ModularityTests | asked | 98.6 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 13:28:39 | T2 tester | 1 | run_tests ModularityTests | asked | 49.1 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; architecture tests green; gate agreed |
