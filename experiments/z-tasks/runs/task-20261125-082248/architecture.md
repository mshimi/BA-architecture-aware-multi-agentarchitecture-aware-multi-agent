# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 1 violations |
| 08:23:10 | plan manager | 1 | ri_violations | asked | 0.0 s | 6 existed, 0 introduced |
| 08:25:00 | T1 coder | 4 | gate | apply_patch | 1.3 s | 6 existed, 0 introduced |
| 08:25:02 | T1 coder | 4 | gate | apply_patch | 1.4 s | 6 existed, 0 introduced |
| 08:25:03 | T1 coder | 4 | gate | apply_patch | 1.4 s | 0 existed, 0 introduced, 6 resolved |
| 08:25:05 | T1 coder | 4 | gate | apply_patch | 1.4 s | 0 existed, 0 introduced, 6 resolved |
| 08:25:06 | T1 coder | 4 | gate | apply_patch | 1.5 s | 0 existed, 0 introduced, 6 resolved |
| 08:25:08 | T1 coder | 4 | gate | apply_patch | 1.5 s | 0 existed, 0 introduced, 6 resolved |
| 08:28:09 | T1 coder | 5 | run_tests ModularityTests | asked | 136.3 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 08:28:28 | T1 coder | 10 | gate | apply_patch | 8.2 s | 0 existed, 0 introduced, 6 resolved |
| 08:30:17 | T2 tester | 1 | run_tests ModularityTests | asked | 77.1 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; architecture tests green; gate agreed |
