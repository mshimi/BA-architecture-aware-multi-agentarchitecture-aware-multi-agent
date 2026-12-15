# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 0 violations |
| 03:14:04 | plan manager | 1 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced |
| 03:16:32 | T1 coder | 6 | gate | move_file | 1.4 s | 0 existed, 0 introduced |
| 03:16:33 | T1 coder | 6 | gate | move_file | 1.4 s | 0 existed, 0 introduced |
| 03:16:35 | T1 coder | 6 | gate | move_file | 1.5 s | 0 existed, 0 introduced |
| 03:16:36 | T1 coder | 6 | gate | move_file | 1.5 s | 0 existed, 0 introduced |
| 03:16:38 | T1 coder | 6 | gate | move_file | 1.5 s | 0 existed, 0 introduced |
| 03:16:39 | T1 coder | 6 | gate | move_file | 1.5 s | 0 existed, 0 introduced |
| 03:16:41 | T1 coder | 6 | gate | move_file | 1.6 s | 0 existed, 0 introduced |
| 03:17:05 | T1 coder | 7 | gate | apply_patch | 1.5 s | 0 existed, 0 introduced |
| 03:17:45 | T1 coder | 8 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced |
| 03:20:00 | T1 coder | 8 | run_tests ModularityTests | asked | 134.6 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 03:21:17 | T2 tester | 1 | run_tests ModularityTests | asked | 70.2 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; architecture tests green; gate agreed |
