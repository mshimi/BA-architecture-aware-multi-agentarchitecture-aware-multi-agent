# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 0 violations |
| 20:17:22 | plan manager | 1 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced |
| 20:19:28 | T1 coder | 7 | gate | move_file | 1.0 s | 0 existed, 0 introduced |
| 20:19:29 | T1 coder | 7 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 20:19:30 | T1 coder | 7 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 20:19:31 | T1 coder | 7 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 20:19:32 | T1 coder | 7 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 20:19:33 | T1 coder | 7 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 20:20:11 | T1 coder | 8 | gate | apply_patch | 0.9 s | 0 existed, 0 introduced |
| 20:20:51 | T1 coder | 10 | gate | apply_patch | 1.0 s | 0 existed, 0 introduced |
| 20:23:06 | T1 coder | 10 | run_tests ModularityTests | asked | 134.2 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 20:24:16 | T2 tester | 1 | run_tests ModularityTests | asked | 65.0 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 20:24:45 | T2 tester | 2 | run_tests ModularityTests | asked | 27.6 s | 1 tests, 0 failed |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; architecture tests green; gate agreed |
