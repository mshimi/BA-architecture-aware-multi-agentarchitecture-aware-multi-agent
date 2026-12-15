# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 0 violations |
| 23:06:18 | plan manager | 1 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced |
| 23:08:06 | T1 coder | 5 | gate | move_file | 1.1 s | 0 existed, 0 introduced |
| 23:08:07 | T1 coder | 5 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 23:08:08 | T1 coder | 5 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 23:08:09 | T1 coder | 5 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 23:08:10 | T1 coder | 5 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 23:08:11 | T1 coder | 5 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 23:08:54 | T1 coder | 7 | gate | apply_patch | 0.9 s | 0 existed, 0 introduced |
| 23:09:09 | T1 coder | 8 | gate | apply_patch | 0.9 s | 0 existed, 0 introduced |
| 23:11:45 | T1 coder | 10 | run_tests ModularityTests | asked | 119.1 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 23:12:55 | T2 tester | 1 | run_tests ModularityTests | asked | 64.5 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; architecture tests green; gate agreed |
