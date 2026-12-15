package agents

import (
	"encoding/json"
	"slices"
	"time"

	"multi_agent/internal/llm"
	"multi_agent/internal/tools"
)

// Role is a kind of worker (blueprint §29). Roles differ only in their
// instructions, the tools they may use, and the result they hand back;
// one loop runs them all.
type Role struct {
	Name         string // "coder", "tester"
	Description  string // what the role does, for the team manager's planning
	Instructions string // the system text of the role
	Capabilities []tools.Capability

	// MaxTestRuns is how often the role may run tests in one attempt of a
	// task, named test classes only (guard G10); 0: no limit. For a role
	// that changes code: a run of the whole suite is the evaluation's job.
	MaxTestRuns int

	// Result is the schema of the role's result. The model hands it in by
	// calling the finish tool; the loop checks it before anyone uses it.
	Result tools.Schema

	// Check looks at a result that fits the schema and says what is still
	// wrong with it, e.g. a plan with a task for an unknown role; "" when
	// it is right. The model gets the message to correct its result.
	// Optional.
	Check func(result json.RawMessage) string
}

// ChangesProject says whether the role changes the project folder or runs
// builds in it (write or execute). Such tasks run alone, and their test
// runs are guarded.
func (r Role) ChangesProject() bool {
	return r.has(tools.CapabilityWrite) || r.has(tools.CapabilityExecute)
}

// runsTestsOnly says whether the role runs tests but changes no code (the
// tester): it runs exactly the tests its plan names.
func (r Role) runsTestsOnly() bool {
	return r.has(tools.CapabilityExecute) && !r.has(tools.CapabilityWrite)
}

func (r Role) has(capability tools.Capability) bool {
	return slices.Contains(r.Capabilities, capability)
}

// Without returns the role without a capability, e.g. without the
// Repository Intelligence for the baseline of the experiment.
func (r Role) Without(capability tools.Capability) Role {
	var kept []tools.Capability
	for _, have := range r.Capabilities {
		if have != capability {
			kept = append(kept, have)
		}
	}
	r.Capabilities = kept
	return r
}

// Budget limits one task; the orchestrator sets it (blueprint §27).
type Budget struct {
	MaxSteps  int           // the most model calls
	MaxTokens int           // the most new input and output tokens over all calls (llm.Usage.Counted); 0 means no limit
	Timeout   time.Duration // 0 means no limit
}

// Task is one piece of work for a worker.
type Task struct {
	ID      string
	Role    Role
	Goal    string // what to do, from the manager's plan
	Context string // facts prepared for the task (Prepared Context Mode, blueprint §44); optional
	Budget  Budget

	// Facts and ExpectedOutput are the typed part of the manager's plan: the
	// files, callers and tests it found, and what must pass at the end. The
	// first message lists them.
	Facts          Facts
	ExpectedOutput ExpectedOutput

	// ArchitectureTests are the project's architecture test classes, e.g.
	// "ModularityTests", named when ExpectedOutput.ModularityTests is set.
	ArchitectureTests []string

	// Continue is the conversation of an earlier run of the same task, e.g.
	// a planning that ended with questions. When it is set, Run sends it
	// again and adds Goal to its last message (the answer to the finish
	// call) instead of building a first message.
	Continue []llm.Message
}

// Status says how a task ended.
type Status string

const (
	StatusFinished    Status = "finished"     // the worker handed in a valid result
	StatusOutOfSteps  Status = "out_of_steps" // MaxSteps were used up
	StatusOutOfTokens Status = "out_of_tokens"
	StatusTimeout     Status = "timeout"
	StatusRefused     Status = "refused" // the model refused the task
	StatusFailed      Status = "failed"  // the model could not be reached; see Outcome.Error
)

// Outcome is what a worker's run produced.
type Outcome struct {
	TaskID string
	Status Status
	Result json.RawMessage // the role's result, valid against Role.Result; set when Status is finished
	Error  string          // why the run failed, for StatusFailed

	Steps     int            // model calls
	Usage     llm.Usage      // tokens over all model calls
	CallUsage []llm.Usage    // tokens of each model call, in order
	ToolCalls map[string]int // calls per tool, finish included
	Duration  time.Duration

	// Effort is the reasoning effort the task's requests carried.
	Effort string

	// FinishRefusals counts the finish calls whose result was refused (the
	// schema or Role.Check); for the manager, the plans it had to correct.
	FinishRefusals int

	// Tools counts this task's tool calls for the experiment: searches,
	// reads, unique files, duplicate reads, lines read, files changed.
	// The finish tool is not in it.
	Tools tools.Snapshot

	// ArchitectureChecks are the checks of the module rules the engine made
	// in this task (see Runtime.Gate), in order.
	ArchitectureChecks []ArchitectureCheck

	// Messages is the whole conversation, for telemetry and debugging. It is
	// left out of the Outcome's JSON; the run store saves it on its own.
	Messages []llm.Message `json:"-"`
}

// The kinds of architecture checks.
const (
	CheckGate  = "gate"  // the engine's check after a write (the gate condition)
	CheckQuery = "query" // an explicit ri_violations
	CheckTests = "tests" // a run_tests that ran an architecture test class
)

// ArchitectureCheck is one check of the module rules a task saw: after a
// write in the gate condition, an explicit ri_violations, or a test run
// with the project's architecture test.
type ArchitectureCheck struct {
	Kind       string        // CheckGate, CheckQuery or CheckTests
	Step       int           // the model call whose tool call it followed
	Trigger    string        // apply_patch, move_file, delete_file, ri_violations or run_tests
	Duration   time.Duration // the check's own time; for tests, the test run's
	Violations []string      // all broken rules now (gate and query)
	Introduced []string      // cyclic edges and rules not there when the run started (gate and query)
	Existing   int           // cyclic edges and rules there when the run started, and still there (gate and query)
	Resolved   int           // cyclic edges and rules there when the run started, gone now (gate and query)
	Groups     []string      // the cycle groups now (gate and query)
	Error      string        // the check failed; the write stands

	// For tests: the architecture classes' tests and failures, and whether
	// the run had other classes too (then its time is the whole run's and
	// is not the check's).
	Tests  int
	Failed int
	Mixed  bool
}
