package agents

import (
	"context"
	"encoding/json"
	"time"

	"multi_agent/internal/llm"
	"multi_agent/internal/tools"
)

// Runtime runs worker agents (Coder, Tester, ...).
type Runtime struct {
	llm   llm.LLM
	tools Tools

	// OnStep is called after every model call, e.g. to show progress.
	// Optional.
	OnStep func(taskID string, step Step)

	// Tracer is told everything a task does, e.g. to save a trace of a
	// run. Optional. Tasks may run at the same time, so its methods may be
	// called from several goroutines at once.
	Tracer Tracer

	// Gate checks the module rules against the run's start (every RI mode;
	// nil in the baseline): an explicit architecture query of any role gets
	// the numbers of cyclic edges and other rules remaining, resolved and
	// introduced since the run started, and is recorded as a check.
	// GateAfterWrites is the gate condition: the engine also checks after
	// every successful call of a write tool, whatever the coder asks.
	Gate            ArchitectureGate
	GateAfterWrites bool

	// Efforts is the reasoning effort of each role (role name -> "low",
	// "medium" or "high"), sent with every request of the role's tasks. A
	// role without an entry gets ClientEffort, the effort the client was
	// made with; the outcome names it either way.
	Efforts      map[string]string
	ClientEffort string
}

// Tools is what the loop needs from the tool catalog (*tools.Catalog is
// the real one): the definitions a role may see, a call with the role's
// capabilities, and the capability of a tool, by which the loop tells a
// read from a write.
type Tools interface {
	Definitions(capabilities ...tools.Capability) []tools.Definition
	Call(ctx context.Context, name string, args json.RawMessage, capabilities ...tools.Capability) tools.Result
	Capability(name string) (tools.Capability, bool)
}

// ArchitectureGate checks the module rules for the agent loop
// (intelligence.Gate is the real one).
type ArchitectureGate interface {
	// Check returns the broken module rules now, compared with the run's
	// start: cyclic edges and other rules remaining, resolved and introduced.
	Check(ctx context.Context) (tools.GateResult, error)
}

// Tracer is told, step by step, what an agent task does.
type Tracer interface {
	// TaskStarted is called before the first model call, with the first
	// request: the role's instructions, the tools and the first message.
	TaskStarted(task Task, request llm.Request)

	// ModelCalled is called after every model call.
	ModelCalled(taskID string, step Step)

	// ToolCalled is called after every tool call, the finish tool included.
	// classes are the test classes of a test run; nil for other tools.
	ToolCalled(taskID string, step int, call llm.ToolCall, result llm.ToolResult, classes []tools.TestClass, duration time.Duration)

	// ArchitectureChecked is called for every check of the module rules the
	// task saw (see ArchitectureCheck).
	ArchitectureChecked(taskID, role string, check ArchitectureCheck)

	// TaskEnded is called when the task ends, however it ends.
	TaskEnded(taskID string, outcome Outcome)
}

// New creates the agent runtime.
func New(model llm.LLM, toolSet Tools) *Runtime {
	return &Runtime{
		llm:   model,
		tools: toolSet,
	}
}
