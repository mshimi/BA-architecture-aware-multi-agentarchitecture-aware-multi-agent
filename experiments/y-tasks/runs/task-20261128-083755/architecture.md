# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 0 violations |
| 08:39:59 | T1 coder | 6 | gate | move_file | 1.3 s | 0 existed, 0 introduced |
| 08:40:00 | T1 coder | 6 | gate | move_file | 1.4 s | 0 existed, 0 introduced |
| 08:40:01 | T1 coder | 6 | gate | move_file | 1.5 s | 0 existed, 0 introduced |
| 08:40:03 | T1 coder | 6 | gate | move_file | 1.4 s | 0 existed, 0 introduced |
| 08:40:04 | T1 coder | 6 | gate | move_file | 1.6 s | 0 existed, 0 introduced |
| 08:40:06 | T1 coder | 6 | gate | move_file | 1.5 s | 0 existed, 0 introduced |
| 08:40:57 | T1 coder | 7 | gate | apply_patch | 1.5 s | 0 existed, 0 introduced |
| 08:41:37 | T1 coder | 8 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced |
| 08:43:50 | T1 coder | 9 | run_tests ModularityTests | asked | 132.4 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 08:46:01 | T2 tester | 1 | run_tests ModularityTests | asked | 74.9 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; architecture tests green; gate agreed |
