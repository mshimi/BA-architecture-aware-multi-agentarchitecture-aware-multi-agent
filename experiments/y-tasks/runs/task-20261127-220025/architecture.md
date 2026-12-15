# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 0 violations |
| 22:00:29 | plan manager | 1 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced |
| 22:02:46 | T1 coder | 11 | gate | move_file | 1.0 s | 0 existed, 0 introduced |
| 22:02:47 | T1 coder | 11 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 22:02:48 | T1 coder | 11 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 22:02:49 | T1 coder | 11 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 22:02:50 | T1 coder | 11 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 22:02:51 | T1 coder | 11 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 22:03:37 | T1 coder | 13 | gate | apply_patch | 1.1 s | 0 existed, 0 introduced |
| 22:03:45 | T1 coder | 14 | gate | apply_patch | 1.0 s | 0 existed, 0 introduced |
| 22:03:46 | T1 coder | 14 | gate | apply_patch | 0.9 s | 0 existed, 0 introduced |
| 22:04:21 | T1 coder | 15 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced |
| 22:06:08 | T1 coder | 16 | run_tests ModularityTests | asked | 105.7 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 22:07:05 | T2 tester | 1 | run_tests ModularityTests | asked | 47.9 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; architecture tests green; gate agreed |
