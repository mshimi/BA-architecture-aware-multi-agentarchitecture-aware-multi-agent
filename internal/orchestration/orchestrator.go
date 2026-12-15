package orchestration

import (
	"context"
	"fmt"
	"strings"
	"time"

	"multi_agent/internal/agents"
)

// Worker runs one task; *agents.Runtime is the real one.
type Worker interface {
	Run(ctx context.Context, task agents.Task) agents.Outcome
}

// Orchestrator runs the tasks of an execution plan (blueprint §27). It is
// deterministic: the manager decides what should happen, the orchestrator
// when, and under which limits.
type Orchestrator struct {
	worker Worker
	roles  map[string]agents.Role
	policy Policy
	store  Store // optional

	// OnTask is called when a task changes its state, e.g. to show
	// progress. Optional.
	OnTask func(task TaskRun)

	// Context prepares the facts about the repository for each task before
	// it starts (Prepared Context Mode). nil in the baseline.
	Context agents.ContextProvider

	// ArchitectureTests are the project's architecture test classes, e.g.
	// "ModularityTests"; every task is told them. Optional.
	ArchitectureTests []string
}

// New creates the orchestrator for the given roles. store may be nil.
func New(worker Worker, roles []agents.Role, policy Policy, store Store) *Orchestrator {
	byName := map[string]agents.Role{}
	for _, role := range roles {
		byName[role.Name] = role
	}
	if policy.MaxParallel < 1 {
		policy.MaxParallel = 1
	}
	return &Orchestrator{worker: worker, roles: byName, policy: policy, store: store}
}

// Policy returns the limits the orchestrator runs tasks under, e.g. for
// the team manager to tell in its plan.
func (o *Orchestrator) Policy() Policy {
	return o.policy
}

// PreparesContext says whether the tasks get a prepared context.
func (o *Orchestrator) PreparesContext() bool {
	return o.Context != nil
}

// Roles returns the worker roles the orchestrator can run, by name.
func (o *Orchestrator) Roles() map[string]agents.Role {
	return o.roles
}

// finished is a task's outcome, sent back by the goroutine that ran it.
type finished struct {
	index   int
	outcome agents.Outcome
}

// Run runs the plan to its end and returns the run. A task starts when the
// tasks it depends on succeeded; it is skipped when one of them did not.
// The error is set when the plan is not valid (nothing runs then) or when
// the run could not be saved.
func (o *Orchestrator) Run(ctx context.Context, plan ExecutionPlan) (Run, error) {
	known := map[string]bool{}
	for name := range o.roles {
		known[name] = true
	}
	if err := plan.Validate(known); err != nil {
		return Run{}, err
	}
	if o.policy.FixedTeam {
		if err := plan.CheckTeam(o.policy.Team()); err != nil {
			return Run{}, err
		}
	}

	run := Run{ID: time.Now().Format("20060102-150405.000"), Plan: plan, Status: RunRunning, Started: time.Now()}
	for _, task := range plan.Tasks {
		run.Tasks = append(run.Tasks, TaskRun{ID: task.ID, Role: task.Role, State: TaskPending})
	}
	var saveErr error
	save := func() {
		if o.store != nil {
			if err := o.store.Save(run); err != nil && saveErr == nil {
				saveErr = fmt.Errorf("the run could not be saved: %w", err)
			}
		}
	}
	changed := func(i int) {
		save()
		if o.OnTask != nil {
			o.OnTask(run.Tasks[i])
		}
	}
	save()

	done := make(chan finished)
	running := 0
	for {
		if ctx.Err() == nil {
			for o.skipAfterFailures(&run, changed) {
				// again, for the dependents of the tasks just skipped
			}
			running += o.startReady(ctx, &run, running, done, changed)
		}
		if running == 0 {
			break
		}
		result := <-done
		running--
		o.record(ctx, &run, result)
		changed(result.index)
	}

	for i := range run.Tasks {
		if run.Tasks[i].State == TaskPending {
			run.Tasks[i].State = TaskCancelled
			run.Tasks[i].Reason = "the run was cancelled"
			changed(i)
		}
	}
	run.Status = RunSucceeded
	for _, task := range run.Tasks {
		if task.State != TaskSucceeded {
			run.Status = RunIncomplete
		}
	}
	if ctx.Err() != nil {
		run.Status = RunCancelled
	}
	run.Ended = time.Now()
	save()
	return run, saveErr
}

// skipAfterFailures skips the pending tasks that depend on a task that
// did not succeed. It reports whether it skipped any: their own
// dependents are skipped in the next call.
func (o *Orchestrator) skipAfterFailures(run *Run, changed func(int)) bool {
	skipped := false
	for i, task := range run.Plan.Tasks {
		if run.Tasks[i].State != TaskPending {
			continue
		}
		for _, dependency := range task.DependsOn {
			state := run.Tasks[indexOf(*run, dependency)].State
			if state == TaskFailed || state == TaskSkipped || state == TaskCancelled {
				run.Tasks[i].State = TaskSkipped
				run.Tasks[i].Reason = fmt.Sprintf("%s did not succeed", dependency)
				changed(i)
				skipped = true
				break
			}
		}
	}
	return skipped
}

// startReady starts the pending tasks whose dependencies succeeded, in
// the order of the plan, as far as the limits allow. It returns how many
// it started.
func (o *Orchestrator) startReady(ctx context.Context, run *Run, running int, done chan<- finished, changed func(int)) int {
	started := 0
	for i, planned := range run.Plan.Tasks {
		if run.Tasks[i].State != TaskPending || !o.dependenciesSucceeded(*run, planned) {
			continue
		}
		used := run.Usage.Counted()
		if o.policy.MaxRunTokens > 0 && used >= o.policy.MaxRunTokens {
			run.Tasks[i].State = TaskSkipped
			run.Tasks[i].Reason = fmt.Sprintf("the run's token budget is used up (%d of %d)", used, o.policy.MaxRunTokens)
			changed(i)
			continue
		}
		// A task that changes files or runs builds runs alone; the next
		// one in the plan waits for it, so the order stays the plan's.
		role := o.roles[planned.Role]
		now := running + started
		if now > 0 && (role.ChangesProject() || o.anyExclusiveRunning(*run) || now >= o.policy.MaxParallel) {
			break
		}

		// The prepared context is built now, not when the plan was made, so
		// it shows the repository as the earlier tasks left it.
		var prepared *agents.PreparedContext
		if o.Context != nil {
			// From the goal, the manager's facts and the earlier results, which
			// name e.g. the files the coder changed.
			made := o.Context.Prepare(ctx, role.Name, planned.Goal+"\n"+taskContext(*run, planned, nil))
			prepared = &made
		}
		task := agents.Task{
			ID:      planned.ID,
			Role:    role,
			Goal:    planned.Goal,
			Context: taskContext(*run, planned, prepared),
			Budget:  o.policy.budgetFor(role.Name, used),

			Facts:             planned.Facts,
			ExpectedOutput:    planned.ExpectedOutput,
			ArchitectureTests: o.ArchitectureTests,
		}
		run.Tasks[i].Prepared = prepared
		run.Tasks[i].State = TaskRunning
		run.Tasks[i].Attempts++
		run.Tasks[i].Budget = task.Budget
		run.Tasks[i].Started = time.Now()
		changed(i)
		go func(index int) {
			done <- finished{index: index, outcome: o.worker.Run(ctx, task)}
		}(i)
		started++
	}
	return started
}

// record takes a task's outcome into the run.
func (o *Orchestrator) record(ctx context.Context, run *Run, result finished) {
	task := &run.Tasks[result.index]
	outcome := result.outcome
	task.Outcome = &outcome
	task.Ended = time.Now()
	run.Usage = run.Usage.Add(outcome.Usage)

	switch {
	case ctx.Err() != nil:
		task.State, task.Reason = TaskCancelled, "the run was cancelled"
	case outcome.Status == agents.StatusFinished && outcome.Blocked():
		task.State, task.Reason = TaskFailed, "the worker is blocked: "+agents.ResultSummary(outcome.Result)
	case outcome.Status == agents.StatusFinished:
		task.State, task.Reason = TaskSucceeded, ""
	case outcome.Status == agents.StatusFailed && task.Attempts <= o.policy.Retries:
		task.State, task.Reason = TaskPending, "started again after: "+outcome.Error
	case outcome.Status == agents.StatusFailed:
		task.State, task.Reason = TaskFailed, outcome.Error
	default:
		task.State, task.Reason = TaskFailed, fmt.Sprintf("the worker ended with %s after %d steps", outcome.Status, outcome.Steps)
	}
}

func (o *Orchestrator) dependenciesSucceeded(run Run, task PlannedTask) bool {
	for _, dependency := range task.DependsOn {
		if run.Tasks[indexOf(run, dependency)].State != TaskSucceeded {
			return false
		}
	}
	return true
}

func (o *Orchestrator) anyExclusiveRunning(run Run) bool {
	for _, task := range run.Tasks {
		if task.State == TaskRunning && o.roles[task.Role].ChangesProject() {
			return true
		}
	}
	return false
}

// taskContext is the context of a task: what the manager prepared, and the
// results of the tasks it depends on (e.g. the files the coder changed,
// for the tester).
func taskContext(run Run, task PlannedTask, prepared *agents.PreparedContext) string {
	var parts []string
	if task.Context != "" {
		parts = append(parts, task.Context)
	}
	if prepared != nil && prepared.Text != "" {
		parts = append(parts, prepared.Text)
	}
	if len(task.DependsOn) > 0 {
		var text strings.Builder
		text.WriteString("Results of the tasks this one builds on:")
		for _, dependency := range task.DependsOn {
			earlier := run.Tasks[indexOf(run, dependency)]
			fmt.Fprintf(&text, "\n- %s (%s): %s", dependency, earlier.Role, earlier.Outcome.Result)
		}
		parts = append(parts, text.String())
	}
	return strings.Join(parts, "\n\n")
}

func indexOf(run Run, id string) int {
	for i, task := range run.Tasks {
		if task.ID == id {
			return i
		}
	}
	return -1
}
