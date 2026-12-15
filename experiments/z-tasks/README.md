# Z tasks: results of Z1 and Z2

Cycle repairs on `test-projects/notjusttours` (tasks under
`benchmark/tasks/notjusttours/Z1A..Z2C`), harness v2.7.0, series `v2.7_Z`.
Model Haiku 4.5, three conditions (`baseline`, `ri_manager`,
`ri_manager+gate`), 20 repetitions per task and condition: 360 runs.

| Task | Experiments (agentlab) | Repetitions |
|---|---|---|
| Z1 | `fe055674`, `b6c601d1`, `7908071f` | 1–10 |
| Z2 | `71a24030` | 1–10 |
| Z1 + Z2 | `7dd4c5ba` | 11–15 |
| Z1 + Z2 | `69433541` (one Z1 job lost to a DNS outage, retried as `a62941d4`) | 16–20 |

**Solved** = status `done` and every property of the task passes. Escalated
runs count as not solved.

## Files

| Path | What |
|---|---|
| `results/Z1-results.md`, `results/Z2-results.md` | the reports |
| `results/RI-description.md` | what the RI gives the agents |
| `runs/telemetry.jsonl` | one line per run (only series `v2.7_Z`) |
| `runs/task-<run id>/` | per run: `report.json`, `telemetry.json`, `diff.patch`, `architecture.md` |
| `z1_report.py`, `z2_report.py` | write the two reports |
| `ri_queries.py` | the RI-queries section of both reports (calls, hit rate, reasons of refused calls) |

The traces (`trace.jsonl`, `trace.md`), the messages and `raw/` are not in
git (about 740 MB). They stay in the local folder `D:\agentlab\results`.

## Make the reports again

The scripts count tool calls from `trace.jsonl`, so they need the full run
folders, not the copy in `runs/`. Z1 first (it writes `z1_runs.json`, which
Z2 reads):

```powershell
python experiments\z-tasks\z1_report.py D:\agentlab\results
python experiments\z-tasks\z2_report.py D:\agentlab\results
```

They write `results/Z1-results.md` and `results/Z2-results.md`.

`runs/` is also what the oracle comparison reads for the gate check times
(`experiments/oracle-comparison/run.ps1 -Timing`).
