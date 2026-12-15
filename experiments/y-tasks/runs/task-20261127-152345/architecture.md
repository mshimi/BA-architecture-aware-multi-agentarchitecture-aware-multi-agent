# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 0 violations |
| 15:23:53 | plan manager | 1 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced |
| 15:25:33 | T1 coder | 5 | gate | move_file | 1.1 s | 0 existed, 0 introduced |
| 15:25:35 | T1 coder | 5 | gate | move_file | 1.1 s | 0 existed, 0 introduced |
| 15:25:36 | T1 coder | 5 | gate | move_file | 1.1 s | 0 existed, 0 introduced |
| 15:25:37 | T1 coder | 5 | gate | move_file | 1.1 s | 0 existed, 0 introduced |
| 15:25:38 | T1 coder | 5 | gate | move_file | 1.1 s | 0 existed, 0 introduced |
| 15:25:39 | T1 coder | 5 | gate | move_file | 1.1 s | 0 existed, 0 introduced |
| 15:26:07 | T1 coder | 6 | gate | apply_patch | 1.2 s | 0 existed, 0 introduced |
| 15:26:23 | T1 coder | 10 | gate | apply_patch | 1.1 s | 0 existed, 0 introduced |
| 15:28:49 | T1 coder | 11 | run_tests ModularityTests | asked | 106.4 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 15:29:52 | T2 tester | 1 | run_tests ModularityTests | asked | 54.7 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; architecture tests green; gate agreed |
