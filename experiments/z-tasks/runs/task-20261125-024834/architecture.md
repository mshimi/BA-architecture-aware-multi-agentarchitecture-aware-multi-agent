# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 1 violations |
| 02:49:12 | plan manager | 1 | ri_violations | asked | 0.0 s | 6 existed, 0 introduced |
| 02:49:14 | plan manager | 2 | ri_violations | asked | 0.0 s | 6 existed, 0 introduced |
| 02:49:14 | plan manager | 2 | ri_violations | asked | 0.0 s | 6 existed, 0 introduced |
| 02:49:40 | plan manager | 4 | ri_violations | asked | 0.0 s | 6 existed, 0 introduced |
| 02:50:48 | T1 coder | 4 | gate | apply_patch | 1.4 s | 6 existed, 0 introduced |
| 02:50:59 | T1 coder | 5 | gate | apply_patch | 1.5 s | 6 existed, 0 introduced |
| 02:51:00 | T1 coder | 5 | gate | apply_patch | 1.4 s | 0 existed, 0 introduced, 6 resolved |
| 02:51:02 | T1 coder | 5 | gate | apply_patch | 1.5 s | 0 existed, 0 introduced, 6 resolved |
| 02:54:05 | T1 coder | 6 | run_tests ModularityTests | asked | 143.2 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 02:55:11 | T1 coder | 3 | gate | apply_patch | 1.5 s | 0 existed, 0 introduced, 6 resolved |
| 02:56:56 | T1 coder | 4 | run_tests ModularityTests | asked | 78.8 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 02:56:57 | T1 coder | 5 | ri_violations | asked | 0.0 s | 0 existed, 0 introduced, 6 resolved |
| 02:58:16 | T2 tester | 1 | run_tests ModularityTests | asked | 74.8 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; architecture tests green; gate agreed |
