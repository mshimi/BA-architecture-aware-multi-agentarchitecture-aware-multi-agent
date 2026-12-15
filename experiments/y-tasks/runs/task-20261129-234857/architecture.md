# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 0 violations |
| 23:49:01 | plan manager | 1 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced |
| 23:51:23 | T1 coder | 8 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 23:51:24 | T1 coder | 8 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 23:51:25 | T1 coder | 8 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 23:51:26 | T1 coder | 8 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 23:51:26 | T1 coder | 8 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 23:51:27 | T1 coder | 8 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 23:51:47 | T1 coder | 9 | gate | apply_patch | 0.9 s | 0 existed, 0 introduced |
| 23:52:21 | T1 coder | 10 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced |
| 23:54:05 | T1 coder | 11 | run_tests ModularityTests | asked | 103.3 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 23:55:00 | T2 tester | 1 | run_tests ModularityTests | asked | 47.7 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; architecture tests green; gate agreed |
