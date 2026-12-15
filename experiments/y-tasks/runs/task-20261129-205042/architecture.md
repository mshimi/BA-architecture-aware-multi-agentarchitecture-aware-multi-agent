# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 0 violations |
| 20:50:45 | plan manager | 1 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced |
| 20:52:31 | T1 coder | 5 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 20:52:32 | T1 coder | 5 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 20:52:33 | T1 coder | 5 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 20:52:34 | T1 coder | 5 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 20:52:35 | T1 coder | 5 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 20:52:36 | T1 coder | 5 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 20:53:01 | T1 coder | 7 | gate | apply_patch | 1.0 s | 0 existed, 0 introduced |
| 20:53:18 | T1 coder | 8 | gate | apply_patch | 0.9 s | 0 existed, 0 introduced |
| 20:53:53 | T1 coder | 9 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced |
| 20:55:39 | T1 coder | 10 | run_tests ModularityTests | asked | 104.4 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 20:55:51 | T1 coder | 14 | gate | apply_patch | 1.0 s | 0 existed, 0 introduced |
| 20:57:32 | T1 coder | 14 | run_tests ModularityTests | asked | 101.3 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 20:58:29 | T2 tester | 1 | run_tests ModularityTests | asked | 51.0 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 20:58:59 | T2 tester | 2 | run_tests ModularityTests | asked | 27.6 s | 1 tests, 0 failed |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; architecture tests green; gate agreed |
