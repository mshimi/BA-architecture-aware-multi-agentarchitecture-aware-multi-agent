# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 0 violations |
| 09:15:09 | plan manager | 1 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced |
| 09:17:50 | T1 coder | 6 | gate | move_file | 1.3 s | 0 existed, 0 introduced |
| 09:17:51 | T1 coder | 6 | gate | move_file | 1.4 s | 0 existed, 0 introduced |
| 09:17:52 | T1 coder | 6 | gate | move_file | 1.5 s | 0 existed, 0 introduced |
| 09:17:54 | T1 coder | 6 | gate | move_file | 1.5 s | 0 existed, 0 introduced |
| 09:17:55 | T1 coder | 6 | gate | move_file | 1.5 s | 0 existed, 0 introduced |
| 09:17:57 | T1 coder | 6 | gate | move_file | 1.5 s | 0 existed, 0 introduced |
| 09:19:54 | T1 coder | 10 | gate | apply_patch | 1.6 s | 0 existed, 0 introduced |
| 09:20:07 | repair-1 manager | 1 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced |
| 09:21:06 | T1 coder | 3 | gate | apply_patch | 1.5 s | 0 existed, 0 introduced |
| 09:23:33 | T1 coder | 4 | run_tests ModularityTests | asked | 122.0 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 09:24:35 | T2 tester | 1 | run_tests ModularityTests | asked | 57.3 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; architecture tests green; gate agreed |
