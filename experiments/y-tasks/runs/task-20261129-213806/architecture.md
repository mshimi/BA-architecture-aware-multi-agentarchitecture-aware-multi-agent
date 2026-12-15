# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 0 violations |
| 21:38:09 | plan manager | 1 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced |
| 21:40:08 | T1 coder | 9 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 21:40:09 | T1 coder | 9 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 21:40:10 | T1 coder | 9 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 21:40:10 | T1 coder | 9 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 21:40:11 | T1 coder | 9 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 21:40:12 | T1 coder | 9 | gate | move_file | 1.1 s | 0 existed, 0 introduced |
| 21:40:46 | T1 coder | 12 | gate | apply_patch | 1.0 s | 0 existed, 0 introduced |
| 21:41:06 | T1 coder | 13 | gate | apply_patch | 0.9 s | 0 existed, 0 introduced |
| 21:41:41 | T1 coder | 14 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced |
| 21:43:43 | T1 coder | 15 | run_tests ModularityTests | asked | 118.8 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 21:43:58 | T1 coder | 19 | gate | apply_patch | 1.0 s | 0 existed, 0 introduced |
| 21:45:41 | T1 coder | 20 | run_tests ModularityTests | asked | 102.3 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 21:46:52 | T2 tester | 1 | run_tests ModularityTests | asked | 63.1 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; architecture tests green; gate agreed |
