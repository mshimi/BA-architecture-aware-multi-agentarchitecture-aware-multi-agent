# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 0 violations |
| 18:48:29 | plan manager | 1 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced |
| 18:50:33 | T1 coder | 7 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 18:50:34 | T1 coder | 7 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 18:50:35 | T1 coder | 7 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 18:50:36 | T1 coder | 7 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 18:50:37 | T1 coder | 7 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 18:50:38 | T1 coder | 7 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 18:51:27 | T1 coder | 8 | gate | apply_patch | 1.0 s | 0 existed, 0 introduced |
| 18:53:45 | T1 coder | 10 | run_tests ModularityTests | asked | 101.7 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 18:54:42 | T2 tester | 1 | run_tests ModularityTests | asked | 47.2 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 18:55:13 | T2 tester | 3 | run_tests ModularityTests | asked | 28.1 s | 1 tests, 0 failed |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; architecture tests green; gate agreed |
