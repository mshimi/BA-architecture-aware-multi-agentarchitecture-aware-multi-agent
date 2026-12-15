# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 0 violations |
| 17:32:10 | plan manager | 1 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced |
| 17:34:38 | T1 coder | 12 | gate | move_file | 1.0 s | 0 existed, 0 introduced |
| 17:34:39 | T1 coder | 12 | gate | move_file | 1.0 s | 0 existed, 0 introduced |
| 17:34:40 | T1 coder | 12 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 17:34:41 | T1 coder | 12 | gate | move_file | 1.0 s | 0 existed, 0 introduced |
| 17:34:42 | T1 coder | 12 | gate | move_file | 1.0 s | 0 existed, 0 introduced |
| 17:34:43 | T1 coder | 12 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 17:34:54 | T1 coder | 13 | gate | apply_patch | 1.1 s | 0 existed, 0 introduced |
| 17:34:55 | T1 coder | 13 | gate | apply_patch | 1.0 s | 0 existed, 0 introduced |
| 17:34:56 | T1 coder | 13 | gate | apply_patch | 1.0 s | 0 existed, 0 introduced |
| 17:34:57 | T1 coder | 13 | gate | apply_patch | 1.0 s | 0 existed, 0 introduced |
| 17:34:58 | T1 coder | 13 | gate | apply_patch | 1.0 s | 0 existed, 0 introduced |
| 17:34:58 | T1 coder | 13 | gate | apply_patch | 1.0 s | 0 existed, 0 introduced |
| 17:35:08 | T1 coder | 14 | gate | apply_patch | 1.0 s | 0 existed, 0 introduced |
| 17:35:20 | T1 coder | 16 | gate | apply_patch | 1.0 s | 0 existed, 0 introduced |
| 17:35:21 | T1 coder | 16 | gate | apply_patch | 1.0 s | 0 existed, 0 introduced |
| 17:35:27 | T1 coder | 18 | gate | apply_patch | 1.0 s | 0 existed, 0 introduced |
| 17:38:01 | T1 coder | 19 | run_tests ModularityTests | asked | 118.4 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 17:38:03 | T1 coder | 20 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced |
| 17:39:22 | T2 tester | 1 | run_tests ModularityTests | asked | 71.7 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; architecture tests green; gate agreed |
