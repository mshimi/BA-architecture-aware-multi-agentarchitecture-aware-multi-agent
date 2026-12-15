# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 0 violations |
| 12:22:33 | T1 coder | 7 | gate | move_file | 1.0 s | 0 existed, 0 introduced |
| 12:22:34 | T1 coder | 7 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 12:22:35 | T1 coder | 7 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 12:22:36 | T1 coder | 7 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 12:22:37 | T1 coder | 7 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 12:22:38 | T1 coder | 7 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 12:22:39 | T1 coder | 7 | gate | apply_patch | 0.9 s | 0 existed, 0 introduced |
| 12:23:01 | T1 coder | 8 | gate | apply_patch | 1.0 s | 0 existed, 0 introduced |
| 12:23:02 | T1 coder | 8 | gate | apply_patch | 0.9 s | 0 existed, 0 introduced |
| 12:23:03 | T1 coder | 8 | gate | apply_patch | 0.9 s | 0 existed, 0 introduced |
| 12:23:07 | T1 coder | 9 | gate | apply_patch | 1.0 s | 0 existed, 0 introduced |
| 12:25:27 | T1 coder | 10 | run_tests ModularityTests | asked | 104.4 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 12:25:34 | T1 coder | 11 | gate | apply_patch | 1.0 s | 0 existed, 0 introduced |
| 12:27:16 | T1 coder | 11 | run_tests ModularityTests | asked | 101.7 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 12:28:28 | T2 tester | 1 | run_tests ModularityTests | asked | 66.2 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; architecture tests green; gate agreed |
