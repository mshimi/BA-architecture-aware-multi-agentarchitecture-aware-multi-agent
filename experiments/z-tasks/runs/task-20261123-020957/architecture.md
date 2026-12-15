# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 2 violations |
| 02:10:28 | plan manager | 1 | ri_violations | asked | 0.0 s | 5 existed, 0 introduced |
| 02:10:41 | plan manager | 2 | ri_violations | asked | 0.0 s | 5 existed, 0 introduced |
| 02:11:28 | T1 coder | 2 | gate | apply_patch | 1.4 s | 0 existed, 0 introduced, 5 resolved |
| 02:14:14 | T1 coder | 3 | run_tests ModularityTests | asked | 127.8 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 02:15:40 | T2 tester | 1 | run_tests ModularityTests | asked | 83.2 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 02:16:59 | T2 tester | 4 | run_tests ModularityTests | asked | 29.1 s | 1 tests, 0 failed |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 1 run, 0 failed |
| verdict | | | | | | no new violation at the end; architecture tests green; gate agreed |
