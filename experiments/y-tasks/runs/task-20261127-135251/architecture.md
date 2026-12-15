# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 0 violations |
| 13:52:58 | plan manager | 1 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced |
| 13:55:01 | T1 coder | 7 | gate | move_file | 1.1 s | 0 existed, 0 introduced |
| 13:55:02 | T1 coder | 7 | gate | move_file | 1.0 s | 0 existed, 0 introduced |
| 13:55:03 | T1 coder | 7 | gate | move_file | 1.1 s | 0 existed, 0 introduced |
| 13:55:04 | T1 coder | 7 | gate | move_file | 1.1 s | 0 existed, 0 introduced |
| 13:55:05 | T1 coder | 7 | gate | move_file | 1.0 s | 0 existed, 0 introduced |
| 13:55:06 | T1 coder | 7 | gate | move_file | 1.0 s | 0 existed, 0 introduced |
| 13:55:07 | T1 coder | 7 | gate | move_file | 1.1 s | 0 existed, 0 introduced |
| 13:56:22 | T1 coder | 9 | gate | apply_patch | 1.1 s | 0 existed, 0 introduced |
| 13:59:12 | T2 tester | 1 | run_tests ModularityTests | asked | 124.9 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; architecture tests green; gate agreed |
