# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 0 violations |
| 19:40:30 | plan manager | 1 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced |
| 19:42:29 | T1 coder | 6 | gate | move_file | 1.0 s | 0 existed, 0 introduced |
| 19:42:30 | T1 coder | 6 | gate | move_file | 1.1 s | 0 existed, 0 introduced |
| 19:42:32 | T1 coder | 6 | gate | move_file | 1.1 s | 0 existed, 0 introduced |
| 19:42:33 | T1 coder | 6 | gate | move_file | 1.1 s | 0 existed, 0 introduced |
| 19:42:34 | T1 coder | 6 | gate | move_file | 1.0 s | 0 existed, 0 introduced |
| 19:42:35 | T1 coder | 6 | gate | move_file | 1.1 s | 0 existed, 0 introduced |
| 19:43:10 | T1 coder | 7 | gate | apply_patch | 1.1 s | 0 existed, 0 introduced |
| 19:43:50 | T1 coder | 8 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced |
| 19:45:39 | T1 coder | 9 | run_tests ModularityTests | asked | 108.8 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 19:46:43 | T2 tester | 1 | run_tests ModularityTests | asked | 54.3 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; architecture tests green; gate agreed |
