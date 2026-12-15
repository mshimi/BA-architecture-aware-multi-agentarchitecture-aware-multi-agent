# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 0 violations |
| 17:24:35 | plan manager | 1 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced |
| 17:26:37 | T1 coder | 6 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 17:26:38 | T1 coder | 6 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 17:26:39 | T1 coder | 6 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 17:26:40 | T1 coder | 6 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 17:26:41 | T1 coder | 6 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 17:26:42 | T1 coder | 6 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 17:26:42 | T1 coder | 6 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 17:27:02 | T1 coder | 7 | gate | apply_patch | 1.0 s | 0 existed, 0 introduced |
| 17:27:09 | T1 coder | 8 | gate | apply_patch | 0.9 s | 0 existed, 0 introduced |
| 17:29:33 | T1 coder | 9 | run_tests ModularityTests | asked | 108.0 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 17:29:33 | T1 coder | 9 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced |
| 17:29:36 | T1 coder | 10 | gate | apply_patch | 1.1 s | 0 existed, 0 introduced |
| 17:31:40 | T2 tester | 1 | run_tests ModularityTests | asked | 114.0 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; architecture tests green; gate agreed |
