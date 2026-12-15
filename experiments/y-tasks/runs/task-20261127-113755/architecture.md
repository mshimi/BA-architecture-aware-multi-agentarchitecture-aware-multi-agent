# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 0 violations |
| 11:39:49 | T1 coder | 7 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 11:39:50 | T1 coder | 7 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 11:39:51 | T1 coder | 7 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 11:39:52 | T1 coder | 7 | gate | move_file | 0.8 s | 0 existed, 0 introduced |
| 11:39:53 | T1 coder | 7 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 11:39:53 | T1 coder | 7 | gate | move_file | 0.8 s | 0 existed, 0 introduced |
| 11:40:37 | T1 coder | 8 | gate | apply_patch | 0.9 s | 0 existed, 0 introduced |
| 11:41:09 | T1 coder | 9 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced |
| 11:42:49 | T1 coder | 10 | run_tests ModularityTests | asked | 98.6 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 11:43:42 | T2 tester | 1 | run_tests ModularityTests | asked | 46.4 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; architecture tests green; gate agreed |
