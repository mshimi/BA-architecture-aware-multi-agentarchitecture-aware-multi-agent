# Y tasks: results of Y1

Refactoring on `test-projects/notjusttours` (tasks under
`benchmark/tasks/notjusttours/Y1A..Y1C`, design `Y-design.md`): move the
social-proof curation out of `catalog` into a new module `socialproof`.
Harness v2.7.0 code, model Haiku 5.5, three conditions (`baseline`,
`ri_manager`, `ri_manager+gate`), 20 repetitions per task and condition:
180 runs. The tasks were not committed when the runs started, so the tree
was dirty and the runs carry no series (pilot runs).

| Experiment (agentlab) | Runs |
|---|---|
| `837345fc` | trial, repetition 1 of Y1A (3 runs; stopped) |
| `b94a51ca` | repetitions 2-10 (81 runs) |
| `a7c30ba1` | repetitions 11-20 (90 runs) |
| `68bbcfe6` | repetition 1 of Y1B and Y1C (6 runs) |

| | baseline | ri_manager | ri_manager+gate |
|---|---|---|---|
| Solved | 42/60 (70 %) | 57/60 (95 %) | 58/60 (97 %) |

**Solved** = agentlab's `Success`: the team finished, the build and the full
suite are green and every hidden property passes.

## Files

| Path | What |
|---|---|
| `results/Y1-results.md` | the report |
| `results/Y1-observations.md` | the hand-written observations, included in the report |
| `runs/telemetry.jsonl` | one line per run (the 180 Y1 runs) |
| `runs/task-<run id>/` | per run: `report.json`, `telemetry.json`, `diff.patch`, `architecture.md` |
| `y_report.py` | writes the report and `y1_runs.json` |

The traces (`trace.jsonl`, `trace.md`), the messages and `raw/` are not in
git. They stay in the local folder `D:\agentlab\results`; the job copies
(with the surefire reports) in `D:\agentlab\runs`.

## Make the report again

The script counts tool calls from `trace.jsonl` and reads the surefire
reports of the unsolved runs, so it needs the full run folders and the job
copies, not the copy in `runs/`:

```powershell
python experiments\y-tasks\y_report.py D:\agentlab\results D:\agentlab\runs
```
