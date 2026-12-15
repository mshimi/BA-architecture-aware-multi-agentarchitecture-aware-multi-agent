# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 0 violations |
| 18:54:25 | plan manager | 1 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced |
| 18:56:18 | T1 coder | 7 | gate | move_file | 1.1 s | 0 existed, 0 introduced |
| 18:56:19 | T1 coder | 7 | gate | move_file | 1.1 s | 0 existed, 0 introduced |
| 18:56:20 | T1 coder | 7 | gate | move_file | 1.1 s | 0 existed, 0 introduced |
| 18:56:21 | T1 coder | 7 | gate | move_file | 1.1 s | 0 existed, 0 introduced |
| 18:56:22 | T1 coder | 7 | gate | move_file | 1.1 s | 0 existed, 0 introduced |
| 18:56:23 | T1 coder | 7 | gate | move_file | 1.0 s | 0 existed, 0 introduced |
| 18:57:06 | T1 coder | 8 | gate | apply_patch | 1.1 s | 0 existed, 0 introduced |
| 18:57:46 | T1 coder | 9 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced |
| 18:59:36 | T1 coder | 10 | run_tests ModularityTests | asked | 109.1 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 19:00:40 | T2 tester | 1 | run_tests ModularityTests | asked | 56.1 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; architecture tests green; gate agreed |
