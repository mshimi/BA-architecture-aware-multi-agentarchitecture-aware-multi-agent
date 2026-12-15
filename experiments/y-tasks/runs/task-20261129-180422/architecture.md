# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 0 violations |
| 18:04:26 | plan manager | 1 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced |
| 18:06:37 | T1 coder | 8 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 18:06:38 | T1 coder | 8 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 18:06:38 | T1 coder | 8 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 18:06:39 | T1 coder | 8 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 18:06:40 | T1 coder | 8 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 18:06:41 | T1 coder | 8 | gate | move_file | 1.0 s | 0 existed, 0 introduced |
| 18:07:11 | T1 coder | 10 | gate | apply_patch | 0.9 s | 0 existed, 0 introduced |
| 18:07:21 | T1 coder | 11 | gate | apply_patch | 0.9 s | 0 existed, 0 introduced |
| 18:09:54 | T1 coder | 13 | run_tests ModularityTests | asked | 117.5 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 18:10:05 | T1 coder | 17 | gate | apply_patch | 1.1 s | 0 existed, 0 introduced |
| 18:11:45 | T1 coder | 17 | run_tests ModularityTests | asked | 99.8 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 18:12:57 | T2 tester | 1 | run_tests ModularityTests | asked | 64.9 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; architecture tests green; gate agreed |
