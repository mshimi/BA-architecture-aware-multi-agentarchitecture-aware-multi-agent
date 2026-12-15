# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 0 violations |
| 16:52:06 | plan manager | 1 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced |
| 16:54:28 | T1 coder | 6 | gate | move_file | 1.1 s | 0 existed, 0 introduced |
| 16:54:28 | T1 coder | 6 | gate | move_file | 1.0 s | 0 existed, 0 introduced |
| 16:54:29 | T1 coder | 6 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 16:54:30 | T1 coder | 6 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 16:54:31 | T1 coder | 6 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 16:54:32 | T1 coder | 6 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 16:54:54 | T1 coder | 7 | gate | apply_patch | 0.9 s | 0 existed, 0 introduced |
| 16:57:29 | T1 coder | 9 | run_tests ModularityTests | asked | 117.5 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 16:58:41 | T2 tester | 1 | run_tests ModularityTests | asked | 65.5 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; architecture tests green; gate agreed |
