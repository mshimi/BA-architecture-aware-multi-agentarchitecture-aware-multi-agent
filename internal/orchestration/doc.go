// Package orchestration contains the Orchestrator (blueprint §26–27).
//
// The Orchestrator is deterministic. It takes the execution plan from the
// Team Manager and decides WHEN each task runs and under which limits; the
// manager decides WHAT should happen.
//
//   - plan.go: ExecutionPlan and PlannedTask, checked before anything runs
//     (IDs, roles, goals, dependencies, no cycle);
//   - orchestrator.go: the scheduler. A task starts when the tasks it
//     depends on succeeded and gets their results in its context; it is
//     skipped when one of them did not. Tasks of roles that change files or
//     run builds run alone, read-only tasks in parallel up to a limit. A
//     task is started again only when the model could not be reached;
//     cancelling the context stops the run;
//   - policy.go: the limits: a budget per role, a token budget for the
//     whole run, parallelism, retries, and the names of the fixed team's
//     roles (guard G1);
//   - run.go: Run and TaskRun, the state of every task, and Store, which
//     saves the run after every change (see persistence/runstore).
//
// A task succeeds when its worker hands in a result that does not say it
// is blocked (agents.Outcome.Blocked); every role's result has a status.
// The orchestrator checks the plan itself, although the manager checked
// it when the model handed it in: it does not trust its caller.
package orchestration
