# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 0 violations |
| 04:01:49 | plan manager | 1 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced |
| 04:03:50 | T1 coder | 7 | gate | move_file | 1.4 s | 0 existed, 0 introduced |
| 04:03:52 | T1 coder | 7 | gate | move_file | 1.5 s | 0 existed, 0 introduced |
| 04:03:53 | T1 coder | 7 | gate | move_file | 1.4 s | 0 existed, 0 introduced |
| 04:03:54 | T1 coder | 7 | gate | move_file | 1.4 s | 0 existed, 0 introduced |
| 04:03:56 | T1 coder | 7 | gate | move_file | 1.4 s | 0 existed, 0 introduced |
| 04:03:57 | T1 coder | 7 | gate | move_file | 1.5 s | 0 existed, 0 introduced |
| 04:04:52 | T1 coder | 9 | gate | apply_patch | 1.5 s | 0 existed, 0 introduced |
| 04:04:57 | T1 coder | 10 | gate | apply_patch | 1.5 s | 0 existed, 0 introduced |
| 04:07:30 | T1 coder | 11 | run_tests ModularityTests | asked | 112.3 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 04:08:33 | T2 tester | 1 | run_tests ModularityTests | asked | 56.2 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; architecture tests green; gate agreed |
