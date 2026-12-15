# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 0 violations |
| 20:27:12 | plan manager | 1 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced |
| 20:29:16 | T1 coder | 7 | gate | move_file | 1.2 s | 0 existed, 0 introduced |
| 20:29:18 | T1 coder | 7 | gate | move_file | 1.3 s | 0 existed, 0 introduced |
| 20:29:19 | T1 coder | 7 | gate | move_file | 1.1 s | 0 existed, 0 introduced |
| 20:29:20 | T1 coder | 7 | gate | move_file | 1.1 s | 0 existed, 0 introduced |
| 20:29:21 | T1 coder | 7 | gate | move_file | 1.1 s | 0 existed, 0 introduced |
| 20:29:22 | T1 coder | 7 | gate | move_file | 1.1 s | 0 existed, 0 introduced |
| 20:30:07 | T1 coder | 9 | gate | apply_patch | 1.1 s | 0 existed, 0 introduced |
| 20:30:18 | T1 coder | 10 | gate | apply_patch | 1.1 s | 0 existed, 0 introduced |
| 20:30:23 | T1 coder | 11 | gate | apply_patch | 1.1 s | 0 existed, 0 introduced |
| 20:32:47 | T1 coder | 12 | run_tests ModularityTests | asked | 106.0 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 20:33:50 | T2 tester | 1 | run_tests ModularityTests | asked | 53.8 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; architecture tests green; gate agreed |
