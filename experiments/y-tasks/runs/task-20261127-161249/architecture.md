# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 0 violations |
| 16:12:54 | plan manager | 1 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced |
| 16:15:07 | T1 coder | 6 | gate | move_file | 1.1 s | 0 existed, 0 introduced |
| 16:15:08 | T1 coder | 6 | gate | move_file | 1.0 s | 0 existed, 0 introduced |
| 16:15:09 | T1 coder | 6 | gate | move_file | 1.2 s | 0 existed, 0 introduced |
| 16:15:10 | T1 coder | 6 | gate | move_file | 1.5 s | 0 existed, 0 introduced |
| 16:15:12 | T1 coder | 6 | gate | move_file | 1.1 s | 0 existed, 0 introduced |
| 16:15:13 | T1 coder | 6 | gate | move_file | 1.1 s | 0 existed, 0 introduced |
| 16:15:14 | T1 coder | 6 | gate | move_file | 1.1 s | 0 existed, 0 introduced |
| 16:16:00 | T1 coder | 9 | gate | apply_patch | 1.1 s | 0 existed, 0 introduced |
| 16:16:40 | T1 coder | 10 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced |
| 16:18:49 | T1 coder | 11 | run_tests ModularityTests | asked | 128.0 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 16:20:10 | T2 tester | 1 | run_tests ModularityTests | asked | 73.6 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; architecture tests green; gate agreed |
