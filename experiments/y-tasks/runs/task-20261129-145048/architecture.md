# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 0 violations |
| 14:50:55 | plan manager | 1 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced |
| 14:53:09 | T1 coder | 8 | gate | move_file | 1.0 s | 0 existed, 0 introduced |
| 14:53:10 | T1 coder | 8 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 14:53:11 | T1 coder | 8 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 14:53:11 | T1 coder | 8 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 14:53:12 | T1 coder | 8 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 14:53:13 | T1 coder | 8 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 14:54:03 | T1 coder | 9 | gate | apply_patch | 0.9 s | 0 existed, 0 introduced |
| 14:56:35 | T1 coder | 11 | run_tests ModularityTests | asked | 116.9 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 14:57:47 | T2 tester | 1 | run_tests ModularityTests | asked | 65.1 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; architecture tests green; gate agreed |
