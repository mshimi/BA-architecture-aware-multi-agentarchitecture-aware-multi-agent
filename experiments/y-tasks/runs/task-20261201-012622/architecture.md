# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 0 violations |
| 01:26:25 | plan manager | 1 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced |
| 01:28:17 | T1 coder | 6 | gate | move_file | 1.0 s | 0 existed, 0 introduced |
| 01:28:18 | T1 coder | 6 | gate | move_file | 1.1 s | 0 existed, 0 introduced |
| 01:28:19 | T1 coder | 6 | gate | move_file | 1.0 s | 0 existed, 0 introduced |
| 01:28:20 | T1 coder | 6 | gate | move_file | 1.0 s | 0 existed, 0 introduced |
| 01:28:21 | T1 coder | 6 | gate | move_file | 1.1 s | 0 existed, 0 introduced |
| 01:28:22 | T1 coder | 6 | gate | move_file | 1.1 s | 0 existed, 0 introduced |
| 01:28:34 | T1 coder | 7 | gate | apply_patch | 1.0 s | 0 existed, 0 introduced |
| 01:28:35 | T1 coder | 7 | gate | apply_patch | 1.1 s | 0 existed, 0 introduced |
| 01:28:36 | T1 coder | 7 | gate | apply_patch | 1.0 s | 0 existed, 0 introduced |
| 01:28:53 | T1 coder | 8 | gate | apply_patch | 1.1 s | 0 existed, 0 introduced |
| 01:28:54 | T1 coder | 8 | gate | apply_patch | 1.1 s | 0 existed, 0 introduced |
| 01:30:38 | T1 coder | 10 | run_tests ModularityTests | asked | 62.5 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 01:32:38 | T2 tester | 1 | run_tests ModularityTests | asked | 112.6 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; architecture tests green; gate agreed |
