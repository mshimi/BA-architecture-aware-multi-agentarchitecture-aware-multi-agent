# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 1 violations |
| 16:29:53 | plan manager | 1 | ri_violations | asked | 0.0 s | 6 existed, 0 introduced |
| 16:31:37 | T1 coder | 6 | gate | apply_patch | 0.8 s | 6 existed, 0 introduced |
| 16:31:46 | T1 coder | 7 | gate | apply_patch | 0.9 s | 6 existed, 0 introduced |
| 16:31:47 | T1 coder | 7 | gate | apply_patch | 0.8 s | 6 existed, 0 introduced |
| 16:31:54 | T1 coder | 8 | gate | apply_patch | 0.9 s | 0 existed, 0 introduced, 6 resolved |
| 16:31:55 | T1 coder | 8 | gate | apply_patch | 0.8 s | 0 existed, 0 introduced, 6 resolved |
| 16:32:02 | T1 coder | 9 | gate | apply_patch | 0.8 s | 0 existed, 0 introduced, 6 resolved |
| 16:32:06 | T1 coder | 10 | gate | apply_patch | 0.8 s | 0 existed, 0 introduced, 6 resolved |
| 16:32:11 | T1 coder | 11 | gate | apply_patch | 0.8 s | 0 existed, 0 introduced, 6 resolved |
| 16:34:19 | T1 coder | 12 | run_tests ModularityTests | asked | 97.5 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 16:35:11 | T2 tester | 1 | run_tests ModularityTests | asked | 46.2 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 16:35:38 | T2 tester | 2 | run_tests ModularityTests | asked | 25.1 s | 1 tests, 0 failed |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; architecture tests green; gate agreed |
