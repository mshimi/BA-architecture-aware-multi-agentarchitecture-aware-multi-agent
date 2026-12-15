# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 0 violations |
| 02:24:16 | plan manager | 1 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced |
| 02:26:41 | T1 coder | 9 | gate | apply_patch | 0.9 s | 0 existed, 0 introduced |
| 02:27:08 | T1 coder | 10 | gate | apply_patch | 0.9 s | 0 existed, 0 introduced |
| 02:27:11 | T1 coder | 11 | gate | delete_file | 0.8 s | 0 existed, 0 introduced |
| 02:27:12 | T1 coder | 11 | gate | delete_file | 0.8 s | 0 existed, 0 introduced |
| 02:27:13 | T1 coder | 11 | gate | delete_file | 0.9 s | 0 existed, 0 introduced |
| 02:27:14 | T1 coder | 11 | gate | delete_file | 0.8 s | 0 existed, 0 introduced |
| 02:27:15 | T1 coder | 11 | gate | delete_file | 0.8 s | 0 existed, 0 introduced |
| 02:27:15 | T1 coder | 11 | gate | delete_file | 0.8 s | 0 existed, 0 introduced |
| 02:27:16 | T1 coder | 11 | gate | delete_file | 0.8 s | 0 existed, 0 introduced |
| 02:29:48 | T1 coder | 12 | run_tests ModularityTests | asked | 118.4 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 02:29:48 | T1 coder | 12 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced |
| 02:30:48 | T2 tester | 1 | run_tests ModularityTests | asked | 52.2 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; architecture tests green; gate agreed |
