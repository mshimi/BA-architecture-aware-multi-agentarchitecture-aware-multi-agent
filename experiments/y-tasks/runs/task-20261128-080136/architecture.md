# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 0 violations |
| 08:01:44 | plan manager | 1 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced |
| 08:04:10 | T1 coder | 7 | gate | move_file | 1.3 s | 0 existed, 0 introduced |
| 08:04:11 | T1 coder | 7 | gate | move_file | 1.4 s | 0 existed, 0 introduced |
| 08:04:13 | T1 coder | 7 | gate | move_file | 1.6 s | 0 existed, 0 introduced |
| 08:04:14 | T1 coder | 7 | gate | move_file | 1.4 s | 0 existed, 0 introduced |
| 08:04:16 | T1 coder | 7 | gate | move_file | 1.5 s | 0 existed, 0 introduced |
| 08:04:19 | T1 coder | 8 | gate | move_file | 1.5 s | 0 existed, 0 introduced |
| 08:04:43 | T1 coder | 9 | gate | apply_patch | 1.6 s | 0 existed, 0 introduced |
| 08:05:23 | T1 coder | 10 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced |
| 08:05:26 | T1 coder | 11 | gate | apply_patch | 1.6 s | 0 existed, 0 introduced |
| 08:07:43 | T1 coder | 12 | run_tests ModularityTests | asked | 113.6 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 08:08:47 | T2 tester | 1 | run_tests ModularityTests | asked | 55.9 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; architecture tests green; gate agreed |
