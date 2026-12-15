# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 0 violations |
| 09:24:40 | T1 coder | 6 | gate | move_file | 1.0 s | 0 existed, 0 introduced |
| 09:24:40 | T1 coder | 6 | gate | move_file | 1.0 s | 0 existed, 0 introduced |
| 09:24:41 | T1 coder | 6 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 09:24:42 | T1 coder | 6 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 09:24:43 | T1 coder | 6 | gate | move_file | 1.0 s | 0 existed, 0 introduced |
| 09:24:44 | T1 coder | 6 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 09:24:45 | T1 coder | 6 | gate | apply_patch | 1.0 s | 0 existed, 0 introduced |
| 09:25:18 | T1 coder | 8 | gate | apply_patch | 1.0 s | 0 existed, 0 introduced |
| 09:27:37 | T1 coder | 10 | run_tests ModularityTests | asked | 102.3 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 09:28:35 | T2 tester | 1 | run_tests ModularityTests | asked | 51.5 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; architecture tests green; gate agreed |
