# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 0 violations |
| 08:02:24 | plan manager | 1 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced |
| 08:05:27 | T1 coder | 7 | gate | move_file | 1.0 s | 0 existed, 0 introduced |
| 08:05:28 | T1 coder | 7 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 08:05:29 | T1 coder | 7 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 08:05:30 | T1 coder | 7 | gate | move_file | 1.0 s | 0 existed, 0 introduced |
| 08:05:31 | T1 coder | 7 | gate | move_file | 0.9 s | 0 existed, 0 introduced |
| 08:05:32 | T1 coder | 7 | gate | move_file | 1.0 s | 0 existed, 0 introduced |
| 08:05:33 | T1 coder | 7 | gate | apply_patch | 1.0 s | 0 existed, 0 introduced |
| 08:06:35 | T1 coder | 10 | gate | apply_patch | 1.0 s | 0 existed, 0 introduced |
| 08:09:04 | T1 coder | 12 | run_tests ModularityTests | asked | 112.1 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 08:10:05 | T2 tester | 1 | run_tests ModularityTests | asked | 55.1 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; architecture tests green; gate agreed |
