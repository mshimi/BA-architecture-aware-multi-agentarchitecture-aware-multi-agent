# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 0 violations |
| 00:56:20 | plan manager | 1 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced |
| 00:58:57 | T1 coder | 7 | gate | move_file | 1.0 s | 0 existed, 0 introduced |
| 00:58:58 | T1 coder | 7 | gate | move_file | 1.0 s | 0 existed, 0 introduced |
| 00:58:59 | T1 coder | 7 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 00:59:00 | T1 coder | 7 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 00:59:01 | T1 coder | 7 | gate | move_file | 1.0 s | 0 existed, 0 introduced |
| 00:59:02 | T1 coder | 7 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 00:59:03 | T1 coder | 7 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 00:59:25 | T1 coder | 8 | gate | apply_patch | 1.0 s | 0 existed, 0 introduced |
| 00:59:36 | T1 coder | 9 | gate | apply_patch | 1.0 s | 0 existed, 0 introduced |
| 01:02:11 | T1 coder | 11 | run_tests ModularityTests | asked | 118.9 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 01:02:13 | T1 coder | 12 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced |
| 01:03:17 | T2 tester | 1 | run_tests ModularityTests | asked | 54.8 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; architecture tests green; gate agreed |
