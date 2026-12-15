# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 0 violations |
| 08:48:32 | plan manager | 1 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced |
| 08:50:23 | T1 coder | 6 | gate | move_file | 1.0 s | 0 existed, 0 introduced |
| 08:50:24 | T1 coder | 6 | gate | move_file | 1.0 s | 0 existed, 0 introduced |
| 08:50:25 | T1 coder | 6 | gate | move_file | 1.0 s | 0 existed, 0 introduced |
| 08:50:26 | T1 coder | 6 | gate | move_file | 1.0 s | 0 existed, 0 introduced |
| 08:50:27 | T1 coder | 6 | gate | move_file | 1.0 s | 0 existed, 0 introduced |
| 08:50:28 | T1 coder | 6 | gate | move_file | 1.0 s | 0 existed, 0 introduced |
| 08:51:26 | T1 coder | 8 | gate | apply_patch | 1.0 s | 0 existed, 0 introduced |
| 08:53:51 | T1 coder | 9 | run_tests ModularityTests | asked | 107.8 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 08:54:46 | T2 tester | 1 | run_tests ModularityTests | asked | 49.7 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; architecture tests green; gate agreed |
