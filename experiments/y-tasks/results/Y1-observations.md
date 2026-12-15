## 7. Observations

- **RI raises the solve rate from 70 % to 95-97 %.** Baseline solved 42 of 60, ri_manager 57 of 60, ri_manager+gate 58 of 60. The
  gap appears on all three texts (baseline 15, 14 and 13 of 20 against 19-20 in both RI conditions); unlike Z1 it does not grow as the
  text says less.
- **The gap is almost all "no plan", an output-format failure.** 16 of the 18 unsolved baseline runs ended before any code was
  written: the manager had worked out the plan, `finish` refused it for its format (assumptions as a string instead of a list, a tool
  call written as text, `tests_reaching` without the full class name, a missing tester task), the manager repeated an error, and
  the 100k manager budget ran out (100-113k new tokens). The RI conditions had this twice in 120 runs. The baseline manager reaches
  `finish` with more context behind it (39 reads and 25 searches per solved run against 31 and 22), so there is less budget left for
  a correction. 43 of 60 baseline runs had at least one refused `finish`, against 32 and 31 with RI. This is a Haiku format effect
  on a tight budget; the harness rule discussed in Y-design.md §9c (one correction call outside the budget for a format-only
  refusal) would probably remove most of it. It is not applied, because the harness stays frozen for the series.
- **The real design failure, "required bean", is rare and the same in every condition.** 5 runs (2 baseline, 2 ri_manager, 1 gate):
  catalog injects the new SPI as a required bean, so the module-sliced tests of `adminnotification` and `pushnotification`, which
  start catalog without `socialproof`, cannot load their context. Every hidden property and `ModularityTests` pass in these runs; only
  the full project suite catches the defect. RI does not prevent it, and the gate cannot see it, because it checks module rules, not
  Spring bean wiring.
- **Cost: RI is cheaper per solved run by about 8-10 %.** Weighted mean of the solved runs: baseline 520k, ri_manager 480k, gate
  471k. Fresh input per solved run drops from 165k to about 148k because the RI managers read and search less. The spread inside a
  cell (for example 385k-767k for Y1A baseline) is larger than the gap, so the cost difference is a tendency, not a result on its own.
- **The gate objected 24 times in 14 of 60 gate runs**, each time to an intermediate coder patch: 25 internal accesses across the new
  boundary (20 socialproof -> catalog internals, 5 the other way) and 3 cycles catalog <-> socialproof. The coder corrected it in the same run, never through
  a repair round. 13 of these 14 runs were solved. The gate adds no measurable benefit in the solve rate (58 against 57) and costs
  nothing measurable either.
- **Time** is flat at about 7-7.5 minutes of agent time per solved run in every cell; the evaluation (full suite, hidden tests)
  takes about as long again.
- **Pilot status.** The runs come from a dirty harness tree (the Y1 tasks were not committed yet), so they carry no series. The
  harness code itself was the frozen v2.7.0 code; only the task files, the task-set test and two READMEs were changed.
