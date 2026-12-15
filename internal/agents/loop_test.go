package agents

import (
	"context"
	"encoding/json"
	"errors"
	"fmt"
	"strings"
	"testing"
	"time"

	"multi_agent/internal/llm"
	"multi_agent/internal/tools"
)

// scriptedLLM answers with the prepared responses, one per call, and keeps
// the requests it got.
type scriptedLLM struct {
	responses []llm.Response
	requests  []llm.Request
	err       error
}

func (s *scriptedLLM) Complete(ctx context.Context, request llm.Request) (llm.Response, error) {
	// A copy: the loop appends to the messages after the call.
	request.Messages = append([]llm.Message(nil), request.Messages...)
	s.requests = append(s.requests, request)
	if s.err != nil {
		return llm.Response{}, s.err
	}
	if len(s.requests) > len(s.responses) {
		return llm.Response{Message: llm.Message{Role: llm.RoleAssistant, Text: "thinking"}, StopReason: llm.StopEnd,
			Usage: llm.Usage{InputTokens: 100, OutputTokens: 10}}, nil
	}
	return s.responses[len(s.requests)-1], nil
}

// calls is a model answer with tool calls.
func calls(toolCalls ...llm.ToolCall) llm.Response {
	return llm.Response{Message: llm.Message{Role: llm.RoleAssistant, ToolCalls: toolCalls}, StopReason: llm.StopToolUse,
		Usage: llm.Usage{InputTokens: 1000, OutputTokens: 50}}
}

func call(id, name, args string) llm.ToolCall {
	return llm.ToolCall{ID: id, Name: name, Arguments: json.RawMessage(args)}
}

// writeTool stands for apply_patch: a tool of the write capability.
type writeTool struct{}

func (writeTool) Name() string                 { return "write" }
func (writeTool) Description() string          { return "Writes." }
func (writeTool) Capability() tools.Capability { return tools.CapabilityWrite }
func (writeTool) Schema() tools.Schema         { return tools.Object(nil) }
func (writeTool) Call(ctx context.Context, args json.RawMessage) tools.Result {
	return tools.Result{Content: "written"}
}

var reader = Role{
	Name:         "reader",
	Instructions: "Read.",
	Capabilities: []tools.Capability{tools.CapabilityRead},
	Result: tools.Object(map[string]tools.Schema{
		"status":  tools.Enum("How it went.", "done", "blocked"),
		"summary": tools.String("What you found."),
	}, "status", "summary"),
}

func newRuntime(model llm.LLM) *Runtime {
	return New(model, tools.NewCatalog(upperTool{}, writeTool{}))
}

func TestRunFinishes(t *testing.T) {
	model := &scriptedLLM{responses: []llm.Response{
		calls(call("1", "upper", `{"text":"order"}`)),
		calls(call("2", "finish", `{"status":"done","summary":"found ORDER"}`)),
	}}
	var steps []Step
	runtime := newRuntime(model)
	runtime.OnStep = func(taskID string, step Step) { steps = append(steps, step) }

	outcome := runtime.Run(context.Background(), Task{ID: "T1", Role: reader, Goal: "Find the order.", Context: "module order", Budget: Budget{MaxSteps: 5}})
	if outcome.Status != StatusFinished || string(outcome.Result) != `{"status":"done","summary":"found ORDER"}` {
		t.Fatalf("got %+v", outcome)
	}
	if outcome.Steps != 2 || len(steps) != 2 || outcome.Usage.InputTokens != 2000 || outcome.ToolCalls["upper"] != 1 || outcome.ToolCalls["finish"] != 1 {
		t.Errorf("counts: %+v, %d steps seen", outcome, len(steps))
	}
	// The task's own tool counts, without finish, and the tokens of each call.
	if outcome.Tools.TotalCalls != 1 || outcome.Tools.Calls["upper"] != 1 || len(outcome.CallUsage) != 2 || outcome.CallUsage[1].OutputTokens != 50 {
		t.Errorf("per task: %+v, %+v", outcome.Tools, outcome.CallUsage)
	}

	// The first request: the role's instructions, its tools plus finish,
	// and the task with its prepared facts and budget.
	first := model.requests[0]
	var names []string
	for _, tool := range first.Tools {
		names = append(names, tool.Name)
	}
	if first.System != "Read." || strings.Join(names, ",") != "upper,finish" {
		t.Errorf("the reader sees %v with system %q", names, first.System)
	}
	if text := first.Messages[0].Text; !strings.Contains(text, "Task: Find the order.") || !strings.Contains(text, "module order") || !strings.Contains(text, "at most 5 model calls") {
		t.Errorf("first message: %s", text)
	}
	// The second request carries the tool's result.
	if got := model.requests[1].Messages[2].ToolResults[0]; got.CallID != "1" || got.Content != "UPPER order" {
		t.Errorf("tool result: %+v", got)
	}
	if len(outcome.Messages) != 5 { // task, call, result, finish, "result accepted"
		t.Errorf("the conversation has %d messages, want 5", len(outcome.Messages))
	}
}

func TestRunRefusesToolsOutsideTheRole(t *testing.T) {
	model := &scriptedLLM{responses: []llm.Response{
		calls(call("1", "write", `{}`)),
		calls(call("2", "finish", `{"status":"blocked","summary":"may not write"}`)),
	}}
	outcome := newRuntime(model).Run(context.Background(), Task{Role: reader, Goal: "Write.", Budget: Budget{MaxSteps: 5}})
	result := model.requests[1].Messages[2].ToolResults[0]
	if !result.IsError || !strings.Contains(result.Content, "not available to this role") {
		t.Errorf("the reader may not write: %+v", result)
	}
	if outcome.Status != StatusFinished {
		t.Errorf("got %s", outcome.Status)
	}
}

func TestRunChecksTheResult(t *testing.T) {
	model := &scriptedLLM{responses: []llm.Response{
		calls(call("1", "finish", `{"status":"finished","summary":"ok"}`)),
		calls(call("2", "upper", `{"text":"a"}`), call("3", "finish", `{"status":"done","summary":"ok"}`)),
		calls(call("4", "finish", `{"status":"done","summary":"ok"}`)),
	}}
	outcome := newRuntime(model).Run(context.Background(), Task{Role: reader, Goal: "Find.", Budget: Budget{MaxSteps: 5}})
	if outcome.Status != StatusFinished || outcome.Steps != 3 {
		t.Fatalf("got %+v", outcome)
	}
	invalid := model.requests[1].Messages[2].ToolResults[0]
	if !invalid.IsError || !strings.Contains(invalid.Content, "status must be one of: done, blocked") {
		t.Errorf("an invalid result must be refused: %+v", invalid)
	}
	mixed := model.requests[2].Messages[4].ToolResults
	if mixed[0].IsError || !mixed[1].IsError || !strings.Contains(mixed[1].Content, "call finish alone") {
		t.Errorf("finish with other calls must be refused, the other call run: %+v", mixed)
	}
}

// TestRunTakesTheFirstValidOfSeveralFinishCalls: a step of finish calls
// only is no mix with other tools; the first valid result ends the task.
// Seen in a run (N2, ri_manager): the plan and an empty finish in one step.
func TestRunTakesTheFirstValidOfSeveralFinishCalls(t *testing.T) {
	model := &scriptedLLM{responses: []llm.Response{
		calls(call("1", "finish", `{}`), call("2", "finish", `{"status":"done","summary":"ok"}`), call("3", "finish", `{}`)),
	}}
	outcome := newRuntime(model).Run(context.Background(), Task{Role: reader, Goal: "Find.", Budget: Budget{MaxSteps: 5}})
	if outcome.Status != StatusFinished || outcome.Steps != 1 || outcome.FinishRefusals != 1 {
		t.Fatalf("got %+v", outcome)
	}
	if !strings.Contains(string(outcome.Result), `"summary":"ok"`) {
		t.Errorf("result = %s", outcome.Result)
	}
}

func TestRunRemindsAndStopsAtTheStepLimit(t *testing.T) {
	model := &scriptedLLM{} // only text, never finish
	outcome := newRuntime(model).Run(context.Background(), Task{Role: reader, Goal: "Find.", Budget: Budget{MaxSteps: 3}})
	if outcome.Status != StatusOutOfSteps || outcome.Steps != 3 || outcome.Result != nil {
		t.Fatalf("got %+v", outcome)
	}
	if text := model.requests[1].Messages[2].Text; !strings.Contains(text, "Call finish") {
		t.Errorf("reminder: %s", text)
	}
	if text := model.requests[2].Messages[4].Text; !strings.Contains(text, "this is your last model call") {
		t.Errorf("last call note: %s", text)
	}
}

func TestRunStopsAtTheTokenLimit(t *testing.T) {
	model := &scriptedLLM{responses: []llm.Response{
		calls(call("1", "upper", `{"text":"a"}`)), // 1,050 tokens
		calls(call("2", "upper", `{"text":"b"}`)), // 2,100
		calls(call("3", "upper", `{"text":"c"}`)), // 3,150: over the limit
	}}
	outcome := newRuntime(model).Run(context.Background(), Task{Role: reader, Goal: "Find.", Budget: Budget{MaxSteps: 10, MaxTokens: 2500}})
	if outcome.Status != StatusOutOfTokens || outcome.Steps != 3 {
		t.Fatalf("got %+v", outcome)
	}
	if text := model.requests[2].Messages[4].Text; !strings.Contains(text, "2100 of 2500 new input and output tokens are used") {
		t.Errorf("token note: %q", text)
	}
}

func TestRunDoesNotCountCachedTokens(t *testing.T) {
	cached := func(id string) llm.Response {
		response := calls(call(id, "upper", `{"text":"a"}`))
		response.Usage.CachedTokens = 900 // of 1,000 input tokens: 150 count per call
		return response
	}
	model := &scriptedLLM{responses: []llm.Response{
		cached("1"), cached("2"), cached("3"),
		calls(call("4", "finish", `{"status":"done","summary":"found"}`)),
	}}
	outcome := newRuntime(model).Run(context.Background(), Task{Role: reader, Goal: "Find.", Budget: Budget{MaxSteps: 10, MaxTokens: 2500}})
	if outcome.Status != StatusFinished || outcome.Steps != 4 {
		t.Fatalf("cached tokens must not count against the limit, got %+v", outcome)
	}
	if !strings.Contains(model.requests[0].Messages[0].Text, "2500 new input and output tokens") {
		t.Errorf("first message: %s", model.requests[0].Messages[0].Text)
	}
}

func TestRunWarnsShortlyBeforeTheStepLimit(t *testing.T) {
	model := &scriptedLLM{responses: []llm.Response{
		calls(call("1", "upper", `{"text":"a"}`)),
		calls(call("2", "upper", `{"text":"b"}`)),
		calls(call("3", "upper", `{"text":"c"}`)),
	}}
	newRuntime(model).Run(context.Background(), Task{Role: reader, Goal: "Find.", Budget: Budget{MaxSteps: 5}})
	if text := model.requests[1].Messages[2].ToolResults; len(text) == 0 {
		t.Fatal("the first answer should hold the tool result")
	}
	// After call 1, 4 calls are left: no warning yet. After call 2, 3 are left.
	if text := model.requests[1].Messages[2].Text; text != "" {
		t.Errorf("no warning with 4 calls left, got %q", text)
	}
	if text := model.requests[2].Messages[4].Text; !strings.Contains(text, "3 model calls are left. If the work is done, call finish now") {
		t.Errorf("warning with 3 calls left: %q", text)
	}
}

func TestRunEndsOnRefusalAndFailure(t *testing.T) {
	refusing := &scriptedLLM{responses: []llm.Response{{Message: llm.Message{Role: llm.RoleAssistant, Text: "I can't."}, StopReason: llm.StopRefusal}}}
	if outcome := newRuntime(refusing).Run(context.Background(), Task{Role: reader, Goal: "x"}); outcome.Status != StatusRefused {
		t.Errorf("refusal: %+v", outcome)
	}
	failing := &scriptedLLM{err: errors.New("anthropic: 401 authentication_error: invalid x-api-key")}
	outcome := newRuntime(failing).Run(context.Background(), Task{Role: reader, Goal: "x"})
	if outcome.Status != StatusFailed || !strings.Contains(outcome.Error, "invalid x-api-key") {
		t.Errorf("failure: %+v", outcome)
	}
}

// slowLLM waits until the context ends, like a call that takes too long.
type slowLLM struct{}

func (slowLLM) Complete(ctx context.Context, request llm.Request) (llm.Response, error) {
	<-ctx.Done()
	return llm.Response{}, ctx.Err()
}

func TestRunStopsAtTheTimeout(t *testing.T) {
	outcome := newRuntime(slowLLM{}).Run(context.Background(), Task{Role: reader, Goal: "x", Budget: Budget{Timeout: 50 * time.Millisecond}})
	if outcome.Status != StatusTimeout {
		t.Errorf("got %+v", outcome)
	}
}

func TestRolesHaveValidResults(t *testing.T) {
	coder := `{"status":"done","summary":"Moved payment out of OrderService.","changed_files":["src/main/java/shop/OrderService.java"]}`
	if message := tools.Validate(Coder.Result, json.RawMessage(coder)); message != "" {
		t.Errorf("coder: %s", message)
	}
	var result CoderResult
	if err := json.Unmarshal([]byte(coder), &result); err != nil || result.ChangedFiles[0] != "src/main/java/shop/OrderService.java" {
		t.Errorf("CoderResult: %+v %v", result, err)
	}
	tester := `{"status":"failed","summary":"One test failed.","tests_run":["OrderTest"],"failures":["OrderTest#places: expected 2 but was 3"]}`
	if message := tools.Validate(Tester.Result, json.RawMessage(tester)); message != "" {
		t.Errorf("tester: %s", message)
	}
}

// recordingTracer writes down what the runtime tells it.
type recordingTracer struct {
	events []string
	start  llm.Request
	end    Outcome
}

func (r *recordingTracer) TaskStarted(task Task, request llm.Request) {
	r.events = append(r.events, "started "+task.ID)
	r.start = request
}

func (r *recordingTracer) ModelCalled(taskID string, step Step) {
	r.events = append(r.events, fmt.Sprintf("model %s %d", taskID, step.Number))
	if step.Started.IsZero() || step.Usage.InputTokens == 0 {
		r.events = append(r.events, "step without time or tokens")
	}
}

func (r *recordingTracer) ToolCalled(taskID string, step int, call llm.ToolCall, result llm.ToolResult, classes []tools.TestClass, duration time.Duration) {
	r.events = append(r.events, fmt.Sprintf("tool %s %d %s: %s", taskID, step, call.Name, result.Content))
}

func (r *recordingTracer) ArchitectureChecked(taskID, role string, check ArchitectureCheck) {
	r.events = append(r.events, fmt.Sprintf("check %s %s %s %s mixed=%v", taskID, role, check.Kind, check.Trigger, check.Mixed))
}

func (r *recordingTracer) TaskEnded(taskID string, outcome Outcome) {
	r.events = append(r.events, "ended "+taskID+" "+string(outcome.Status))
	r.end = outcome
}

func TestRunTellsTheTracerEverything(t *testing.T) {
	model := &scriptedLLM{responses: []llm.Response{
		calls(call("1", "upper", `{"text":"order"}`)),
		calls(call("2", "finish", `{"status":"done","summary":"found ORDER"}`)),
	}}
	tracer := &recordingTracer{}
	runtime := newRuntime(model)
	runtime.Tracer = tracer

	runtime.Run(context.Background(), Task{ID: "T1", Role: reader, Goal: "Find the order.", Budget: Budget{MaxSteps: 5}})
	want := []string{
		"started T1",
		"model T1 1",
		"tool T1 1 upper: UPPER order",
		"model T1 2",
		"tool T1 2 finish: result accepted",
		"ended T1 finished",
	}
	if strings.Join(tracer.events, "\n") != strings.Join(want, "\n") {
		t.Errorf("events:\n%s\nwant:\n%s", strings.Join(tracer.events, "\n"), strings.Join(want, "\n"))
	}
	if tracer.start.System != "Read." || len(tracer.start.Messages) != 1 || tracer.end.Steps != 2 {
		t.Errorf("start %+v, end %+v", tracer.start, tracer.end)
	}
}
