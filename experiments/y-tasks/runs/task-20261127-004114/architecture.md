# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 0 violations |
| 00:41:22 | plan manager | 1 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced |
| 00:43:26 | T1 coder | 7 | gate | move_file | 1.6 s | 0 existed, 0 introduced |
| 00:43:27 | T1 coder | 7 | gate | move_file | 1.5 s | 0 existed, 0 introduced |
| 00:43:29 | T1 coder | 7 | gate | move_file | 1.8 s | 0 existed, 0 introduced |
| 00:43:31 | T1 coder | 7 | gate | move_file | 2.0 s | 0 existed, 0 introduced |
| 00:43:33 | T1 coder | 7 | gate | move_file | 2.2 s | 0 existed, 0 introduced |
| 00:43:35 | T1 coder | 7 | gate | move_file | 1.8 s | 0 existed, 0 introduced |
| 00:43:43 | T1 coder | 8 | gate | apply_patch | 1.7 s | 0 existed, 0 introduced |
| 00:43:59 | T1 coder | 9 | gate | apply_patch | 1.6 s | 0 existed, 0 introduced |
| 00:44:08 | T1 coder | 10 | gate | apply_patch | 1.8 s | 0 existed, 0 introduced |
| 00:44:19 | T1 coder | 11 | gate | apply_patch | 1.6 s | 0 existed, 0 introduced |
| 00:45:11 | T1 coder | 12 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced |
| 00:48:14 | T1 coder | 13 | run_tests ModularityTests | asked | 137.0 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 00:49:25 | T2 tester | 1 | run_tests ModularityTests | asked | 64.4 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; architecture tests green; gate agreed |
