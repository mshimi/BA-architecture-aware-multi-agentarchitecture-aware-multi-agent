# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 0 violations |
| 04:52:06 | plan manager | 1 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced |
| 04:54:23 | T1 coder | 8 | gate | move_file | 1.4 s | 0 existed, 0 introduced |
| 04:54:24 | T1 coder | 8 | gate | move_file | 1.4 s | 0 existed, 0 introduced |
| 04:54:26 | T1 coder | 8 | gate | move_file | 1.5 s | 0 existed, 0 introduced |
| 04:54:27 | T1 coder | 8 | gate | move_file | 1.4 s | 0 existed, 0 introduced |
| 04:54:29 | T1 coder | 8 | gate | move_file | 1.5 s | 0 existed, 0 introduced |
| 04:54:30 | T1 coder | 8 | gate | move_file | 1.4 s | 0 existed, 0 introduced |
| 04:55:09 | T1 coder | 9 | gate | apply_patch | 1.5 s | 0 existed, 0 introduced |
| 04:55:50 | T1 coder | 10 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced |
| 04:57:43 | T1 coder | 11 | run_tests ModularityTests | asked | 111.6 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 04:57:50 | T1 coder | 12 | gate | apply_patch | 1.5 s | 0 existed, 0 introduced |
| 05:00:06 | T1 coder | 13 | run_tests ModularityTests | asked | 94.9 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 05:01:07 | T2 tester | 1 | run_tests ModularityTests | asked | 55.1 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; architecture tests green; gate agreed |
