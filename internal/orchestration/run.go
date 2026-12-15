package orchestration

import (
	"time"

	"multi_agent/internal/agents"
	"multi_agent/internal/llm"
)

// Run is one execution of a plan: the state of every task and what it
// produced. It is saved after every change (see Store).
type Run struct {
	ID      string
	Plan    ExecutionPlan
	Status  RunStatus
	Tasks   []TaskRun // in the order of the plan
	Usage   llm.Usage // all model calls of all tasks
	Started time.Time
	Ended   time.Time
}

// RunStatus says how a run ended.
type RunStatus string

const (
	RunRunning    RunStatus = "running"
	RunSucceeded  RunStatus = "succeeded"  // every task succeeded
	RunIncomplete RunStatus = "incomplete" // some task failed or was skipped
	RunCancelled  RunStatus = "cancelled"
)

// TaskRun is the state of one task of a run.
type TaskRun struct {
	ID       string
	Role     string
	State    TaskState
	Reason   string // why the task failed or was skipped
	Attempts int
	Budget   agents.Budget
	Prepared *agents.PreparedContext // the context prepared for the last attempt; nil without one
	Outcome  *agents.Outcome         // of the last attempt
	Started  time.Time
	Ended    time.Time
}

// TaskState is where a task is.
type TaskState string

const (
	TaskPending   TaskState = "pending"
	TaskRunning   TaskState = "running"
	TaskSucceeded TaskState = "succeeded" // the worker handed in a result that is not "blocked"
	TaskFailed    TaskState = "failed"
	TaskSkipped   TaskState = "skipped" // a task it depends on did not succeed, or the run's budget is used up
	TaskCancelled TaskState = "cancelled"
)

// Store saves runs (blueprint: result persistence). The orchestrator saves
// the run after every change of a task's state, so a run that stops
// halfway can still be read.
type Store interface {
	Save(run Run) error
}
