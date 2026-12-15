# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 0 violations |
| 06:33:47 | plan manager | 1 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced |
| 06:35:46 | T1 coder | 6 | gate | move_file | 1.3 s | 0 existed, 0 introduced |
| 06:35:47 | T1 coder | 6 | gate | move_file | 1.4 s | 0 existed, 0 introduced |
| 06:35:49 | T1 coder | 6 | gate | move_file | 1.4 s | 0 existed, 0 introduced |
| 06:35:50 | T1 coder | 6 | gate | move_file | 1.5 s | 0 existed, 0 introduced |
| 06:35:52 | T1 coder | 6 | gate | move_file | 1.4 s | 0 existed, 0 introduced |
| 06:35:53 | T1 coder | 6 | gate | move_file | 1.5 s | 0 existed, 0 introduced |
| 06:36:13 | T1 coder | 7 | gate | apply_patch | 1.5 s | 0 existed, 0 introduced |
| 06:36:30 | T1 coder | 9 | gate | apply_patch | 1.6 s | 0 existed, 0 introduced |
| 06:37:10 | T1 coder | 10 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced |
| 06:39:08 | T1 coder | 11 | run_tests ModularityTests | asked | 116.8 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 06:39:13 | T1 coder | 12 | gate | apply_patch | 1.5 s | 0 existed, 0 introduced |
| 06:40:17 | T2 tester | 1 | run_tests ModularityTests | asked | 55.8 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; architecture tests green; gate agreed |
