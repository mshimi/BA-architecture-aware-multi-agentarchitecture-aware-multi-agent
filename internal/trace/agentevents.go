package trace

import (
	"time"

	"multi_agent/internal/agents"
	"multi_agent/internal/llm"
	"multi_agent/internal/tools"
)

// The Recorder is the agents.Tracer of the runtime: these methods turn what
// an agent task does into events.

// TaskStarted records what the model of a task is told before its first call.
func (r *Recorder) TaskStarted(task agents.Task, request llm.Request) {
	var tools []string
	for _, tool := range request.Tools {
		tools = append(tools, tool.Name)
	}
	// A continued task (e.g. the planning after the arbiter's answer) is
	// told the last message; the earlier ones are in its first run's events.
	message := ""
	if len(task.Continue) > 0 {
		message = request.Messages[len(request.Messages)-1].Text
	} else if len(request.Messages) > 0 {
		message = request.Messages[0].Text
	}
	r.Record(Event{Kind: KindTaskStarted, Task: task.ID, Role: task.Role.Name,
		System: request.System, Tools: tools, Message: message})
}

// ModelCalled records one model call: its text, its tool calls and tokens.
func (r *Recorder) ModelCalled(taskID string, step agents.Step) {
	usage := step.Usage
	r.Record(Event{Kind: KindModelCall, Time: step.Started, Task: taskID, Step: step.Number,
		Seconds: step.Duration.Seconds(), Usage: &usage, Status: string(step.StopReason),
		Text: step.Text, ToolCalls: step.ToolCalls})
}

// ToolCalled records one tool call with its result, and for a test run
// the classes it ran, so every test result is data.
func (r *Recorder) ToolCalled(taskID string, step int, call llm.ToolCall, result llm.ToolResult, classes []tools.TestClass, duration time.Duration) {
	event := Event{Kind: KindToolCall, Task: taskID, Step: step, Seconds: duration.Seconds(),
		Tool: call.Name, Arguments: call.Arguments, Result: result.Content, IsError: result.IsError}
	if len(classes) > 0 {
		event.Data = map[string]any{"classes": classes}
	}
	r.Record(event)
}

// ArchitectureChecked records one check of the module rules.
func (r *Recorder) ArchitectureChecked(taskID, role string, check agents.ArchitectureCheck) {
	r.Record(Event{Kind: KindArchitectureCheck, Task: taskID, Role: role, Step: check.Step, Seconds: check.Duration.Seconds(),
		Tool: check.Trigger, Data: CheckData{Kind: check.Kind, Violations: check.Violations, Introduced: check.Introduced,
			Existing: check.Existing, Resolved: check.Resolved, Groups: check.Groups,
			Tests: check.Tests, Failed: check.Failed, Mixed: check.Mixed, Error: check.Error}})
}

// TaskEnded records how a task ended, with its totals.
func (r *Recorder) TaskEnded(taskID string, outcome agents.Outcome) {
	usage := outcome.Usage
	r.Record(Event{Kind: KindTaskEnded, Task: taskID, Status: string(outcome.Status), Reason: outcome.Error,
		Step: outcome.Steps, Seconds: outcome.Duration.Seconds(), Usage: &usage,
		Data: map[string]any{"tool_calls": outcome.ToolCalls, "result": outcome.Result}})
}
