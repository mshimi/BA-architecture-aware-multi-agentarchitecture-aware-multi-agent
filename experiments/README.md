# Experiment runs

The 540 recorded runs were copied from
`D:/programmierung/Go/architecture-aware-multi-agent/experiments`.

| Dataset | Runs | Documentation | Results |
|---|---:|---|---|
| Z1 and Z2 cycle repairs | 360 | [Z tasks](z-tasks/README.md) | [Z1](z-tasks/results/Z1-results.md), [Z2](z-tasks/results/Z2-results.md) |
| Y1 module extraction | 180 | [Y tasks](y-tasks/README.md) | [Y1](y-tasks/results/Y1-results.md) |

Each dataset contains `runs/telemetry.jsonl` and a `runs/task-<run id>/`
folder per run with its report, telemetry, patch and architecture report.
The report scripts and their existing result data are included.

Full traces, messages and raw API exchanges remain in `D:/agentlab/results`;
the report scripts require those original artifacts to regenerate reports.
