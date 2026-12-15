# Architecture checks of a run

What the team saw about the module rules, and when. "Violations (RI)" are the Repository Intelligence's Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).

| when | agent | step | check | trigger | duration | result |
|---|---|---|---|---|---|---|
| before the task | harness | – | violations (RI) | – | – | 1 violations |
| 03:46:25 | plan manager | 1 | ri_violations | asked | 0.0 s | 6 existed, 0 introduced |
| 03:46:27 | plan manager | 2 | ri_violations | asked | 0.0 s | 6 existed, 0 introduced |
| 03:49:38 | T1 coder | 7 | gate | move_file | 1.4 s | 6 existed, 0 introduced |
| 03:49:59 | T1 coder | 8 | gate | apply_patch | 1.5 s | 0 existed, 0 introduced, 6 resolved |
| 03:50:45 | T1 coder | 10 | gate | apply_patch | 1.6 s | 0 existed, 0 introduced, 6 resolved |
| 03:53:32 | T1 coder | 11 | run_tests ModularityTests | asked | 143.3 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| 03:54:57 | T2 tester | 1 | run_tests ModularityTests | asked | 70.5 s | 1 tests, 0 failed (mixed run: its time is the whole run's) |
| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests did not run |
| verdict | | | | | | no new violation at the end |
