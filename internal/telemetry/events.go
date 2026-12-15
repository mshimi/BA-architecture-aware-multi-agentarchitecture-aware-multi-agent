package telemetry

import (
	"time"

	"multi_agent/internal/evaluation"
)

// TaskRecord is the telemetry of one user task, the unit of the
// experiment: what it cost, how much the agents explored, how big the
// prepared contexts were, and whether the result is good (research concept
// §16–17; research plan §66–69).
type TaskRecord struct {
	TaskID      string
	Description string
	Mode        string // "baseline", "ri_manager" or "repository_intelligence"
	Condition   string // the mode, and "+gate" for ri_manager with the gate; the unit of the comparison
	Provider    string
	Model       string
	Project     string
	SnapshotID  string // the analyzed repository before the task
	Started     time.Time
	Seconds     float64 // the team's wall time, without the evaluation
	Setup       Setup   // what the run was made with

	// ReEvaluates names the run whose change this record evaluated again
	// (benchmark re-evaluate: the same diff, a fresh evaluation, the old
	// run's tokens and time); Superseded names the record that replaced
	// this one. Both empty for an ordinary run.
	ReEvaluates string `json:",omitempty"`
	Superseded  string `json:",omitempty"`

	Status       string // the team's: done, failed, escalated (v1: questions)
	Success      bool   // done, and the evaluation found nothing wrong (see Quality.Passed)
	RepairRounds int
	Problem      string
	PlanRefusals int // plans the manager handed in that were refused and corrected (schema, facts, paths)

	// The manager's questions: all of them over all rounds, the rounds (1
	// when the arbiter answered, 2 when the manager asked again), and the
	// questions that came with a plan that ran.
	Questions      int
	QuestionRounds int
	OpenQuestions  int
	Arbitrated     bool // the arbiter answered the manager's questions
	Escalated      bool // the manager asked again after the answer; not successful

	Tokens      Tokens // manager and workers, every attempt
	Steps       int    // model calls of the manager and the workers
	Exploration Exploration
	Context     ContextSize
	Quality     *evaluation.Quality // nil when the task was not evaluated
	Agents      []AgentRecord

	Architecture ArchitectureRecord // the module-rule checks the team saw
}

// ArchitectureRecord sums up the checks of the module rules during a task
// (milestones 6 and 7 of v2.1.0). Milestone 6 fills the gate's numbers;
// milestone 7 the rest.
type ArchitectureRecord struct {
	ChecksSeen           int     // all checks the team saw
	ChecksByGate         int     // engine checks after a write, and explicit ri_violations
	ChecksByTests        int     // run_tests with an architecture test
	CheckSeconds         float64 // their time together
	ViolationsIntroduced int     // distinct violations a check reported as introduced
	ViolationsRemoved    int     // of those, gone by the last check
	StepsSurvived        []int   // per removed violation
	FinalViolations      int     // the evaluation's ViolationsAfter
	ArchitectureTestRuns int     // run_tests with an architecture test, mixed runs included

	// The gate against the project's own architecture test (ModularityTests
	// in the evaluation), the ground truth. GateCompared is false when the
	// test did not run or no check was made; then the two counts mean
	// nothing. A false positive is a violation the gate's last check showed
	// that the test does not confirm; a miss is a failing test the gate's
	// last check did not show.
	GateCompared       bool
	GateFalsePositives int
	GateMisses         int
}

// Setup is what a run was made with: the program's version and the limits.
// Runs of the experiment are only comparable when it is the same.
type Setup struct {
	ToolCommit    string           // the git commit of this program; empty when unknown
	ToolDirty     bool             // the program had changes that were not committed
	Limits        map[string]Limit // per role: "manager", "coder", "tester", and "default" for others
	MaxRunTokens  int              // the limit of one run of the plan, all tasks together
	TokenCounting string           // what the token limits count
	Effort        string           // how much the model thinks (output_config.effort); empty: not sent
	Gate          bool             // the gate condition (agentic-se -gate)
	MaxAnswer     int              // the most tokens of one answer, thinking included (max_tokens)

	// The program that produced the record (internal/version): runs are
	// only comparable when all of these are equal (CheckSeries).
	Harness       string            // the harness version, e.g. "v2.0.0"
	PromptHash    string            // all prompt templates
	ConfigHash    string            // the behaviour-relevant limits and the efforts
	TaskSetHash   string            // the task set in use; empty outside a benchmark
	Task          string            // the benchmark task, e.g. "Z1A" (the folder of the hidden tests); empty outside a benchmark
	ProjectCommit string            // the pinned commit of the project under test (project.json)
	Efforts       map[string]string // the effort of each role
	Series        string            // the -series name; empty for pilot and debugging runs

	// ArchitectureTests are the project's architecture test classes the
	// evaluation counted (-architecture-tests). Not in the config hash (they
	// are per project), but a series must not mix evaluations of different
	// classes, so CheckSeries compares them.
	ArchitectureTests []string
}

// Limit is the budget of one role.
type Limit struct {
	MaxSteps       int // model calls
	MaxTokens      int
	TimeoutSeconds float64
}

// Tokens counts the tokens of model calls.
type Tokens struct {
	Input  int // all tokens read, cached ones included
	Cached int // the part of Input read from the prompt cache
	Output int
	Total  int // Input + Output
}

// Exploration counts the tool calls: how much an agent searched and read.
type Exploration struct {
	ToolCalls   int
	ToolErrors  int
	SearchCalls int // search_code
	ReadCalls   int // read_file
	ListCalls   int // list_files
	RIQueries   int // calls of the Repository Intelligence and architecture capabilities (the ri_ tools)

	FileReads      int
	UniqueFiles    int
	DuplicateReads int // reads of a file that had been read before, by any agent of the task
	LinesRead      int
	Characters     int // characters the tools returned to the model

	FilesWritten int
	LinesAdded   int
	LinesRemoved int

	// Truncated are results cut at their tool's limit, Withheld results the
	// agent loop held back because the step's results were full.
	Truncated int
	Withheld  int

	// ExplorationReads are the distinct files read that are not among the
	// changed files: the reading a plan can save. Reading the files one
	// changes is unavoidable in every condition.
	ExplorationReads int
}

// ContextSize sums up the prepared contexts of a task.
type ContextSize struct {
	Prepared int // contexts prepared (manager and workers)
	Tokens   int // their estimated size together
	Dropped  int // items their budgets left out
}

// AgentRecord is one agent's part of a task: the manager's planning or a
// worker's task.
type AgentRecord struct {
	Run           int    // the plan it belongs to: 0 the first, 1 the first repair
	ID            string // "plan", "repair-1", or the task ID, e.g. "T1"
	Role          string
	State         string // the task's end, e.g. "succeeded", or the planning's, e.g. "finished"
	Attempts      int    // workers: how often the task was started
	Steps         int
	Seconds       float64
	Tokens        Tokens   // of the last attempt
	Calls         []Tokens // of each model call of the last attempt
	Exploration   Exploration
	ContextTokens int // the size of its prepared context; 0 without one

	FinishRefusals int // results it handed in that were refused; for the manager, refused plans

	Arbitrated bool   // the manager's planning after the arbiter's answer (ID "plan-arbiter")
	Effort     string // the reasoning effort of its requests; empty in records before milestone 8
}
