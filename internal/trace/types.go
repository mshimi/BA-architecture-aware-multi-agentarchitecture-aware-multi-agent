package trace

import (
	"encoding/json"
	"time"

	"multi_agent/internal/llm"
)

// The kinds of events.
const (
	KindRunStarted  = "run_started"  // the run's settings, in Data
	KindTaskStarted = "task_started" // an agent task: instructions, tools, first message
	KindModelCall   = "model_call"   // one model call: text and tool calls
	KindToolCall    = "tool_call"    // one tool call: arguments and result
	KindTaskEnded   = "task_ended"   // how an agent task ended
	KindTaskState   = "task_state"   // the orchestrator changed a task's state
	KindPlan        = "plan"         // the team manager's plan, in Data
	KindRaw         = "raw"          // one HTTP exchange with the provider, in Files
	KindDiff        = "diff"         // what the team changed, in Files
	KindEvaluation  = "evaluation"   // the check after the task, in Data
	KindRunEnded    = "run_ended"    // the summary of the run, in Data

	// KindArchitectureCheck is one check of the module rules a task saw:
	// the gate after a write, an explicit ri_violations, or a test run with
	// the architecture test; Tool is its trigger, Data the CheckData.
	KindArchitectureCheck = "architecture_check"
)

// CheckData is the Data of an architecture_check event.
type CheckData struct {
	Kind       string   `json:"kind"` // gate, query or tests
	Violations []string `json:"violations,omitempty"`
	Introduced []string `json:"introduced,omitempty"`
	Existing   int      `json:"existing,omitempty"`
	Resolved   int      `json:"resolved,omitempty"`
	Groups     []string `json:"groups,omitempty"`
	Tests      int      `json:"tests,omitempty"`
	Failed     int      `json:"failed,omitempty"`
	Mixed      bool     `json:"mixed,omitempty"`
	Error      string   `json:"error,omitempty"`
}

// Event is one line of trace.jsonl. Only the fields of its kind are set.
type Event struct {
	Seq  int       `json:"seq"`  // 1, 2, 3, ... in the order they were recorded
	Time time.Time `json:"time"` // when it happened; for a model call, when it was sent
	Kind string    `json:"kind"`

	Task    string     `json:"task,omitempty"` // the agent task, e.g. "plan" or "T1"
	Role    string     `json:"role,omitempty"`
	Step    int        `json:"step,omitempty"`    // the model call of the task, from 1
	Seconds float64    `json:"seconds,omitempty"` // how long it took
	Usage   *llm.Usage `json:"usage,omitempty"`   // tokens of a model call, or of a whole task

	// A task's start: what the model is told.
	System  string   `json:"system,omitempty"`  // the role's instructions
	Tools   []string `json:"tools,omitempty"`   // the tools it may call
	Message string   `json:"message,omitempty"` // the first message: task, prepared facts, budget

	// A model call.
	Text      string         `json:"text,omitempty"`
	ToolCalls []llm.ToolCall `json:"tool_calls,omitempty"`

	// A tool call.
	Tool      string          `json:"tool,omitempty"`
	Arguments json.RawMessage `json:"arguments,omitempty"`
	Result    string          `json:"result,omitempty"`
	IsError   bool            `json:"is_error,omitempty"`

	Status string   `json:"status,omitempty"` // a stop reason, task state or HTTP status
	Reason string   `json:"reason,omitempty"` // why it failed, when it did
	Files  []string `json:"files,omitempty"`  // files written for the event, relative to the trace folder
	Data   any      `json:"data,omitempty"`   // a plan, an evaluation, a summary
}
