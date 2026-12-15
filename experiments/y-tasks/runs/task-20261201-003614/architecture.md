# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 0 violations |
| 00:36:21 | plan manager | 1 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced |
| 00:38:54 | T1 coder | 9 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 00:38:55 | T1 coder | 9 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 00:38:55 | T1 coder | 9 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 00:38:56 | T1 coder | 9 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 00:38:57 | T1 coder | 9 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 00:38:58 | T1 coder | 9 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 00:40:42 | T1 coder | 11 | gate | apply_patch | 1.0 s | 0 existed, 0 introduced |
| 00:43:28 | T1 coder | 12 | run_tests ModularityTests | asked | 130.0 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 00:43:28 | T1 coder | 12 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced |
| 00:44:49 | T2 tester | 1 | run_tests ModularityTests | asked | 72.5 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; architecture tests green; gate agreed |
