package agents

import (
	"context"
	"encoding/json"
	"testing"

	"multi_agent/internal/llm"
	"multi_agent/internal/tools"
)

// callerTool remembers who called it.
type callerTool struct{ seen *[]tools.CallInfo }

func (callerTool) Name() string                 { return "who" }
func (callerTool) Description() string          { return "Says who calls." }
func (callerTool) Capability() tools.Capability { return tools.CapabilityRead }
func (callerTool) Schema() tools.Schema         { return tools.Object(nil) }
func (c callerTool) Call(ctx context.Context, args json.RawMessage) tools.Result {
	info, _ := tools.CallFrom(ctx)
	*c.seen = append(*c.seen, info)
	info.Counter.Add("who")
	return tools.Result{Content: "ok"}
}

func TestToolsKnowTheirCaller(t *testing.T) {
	var seen []tools.CallInfo
	runtime := New(nil, tools.NewCatalog(callerTool{&seen}))
	task := Task{ID: "T2", Role: Tester, Goal: "x", Budget: Budget{MaxSteps: 3},
		ExpectedOutput: ExpectedOutput{Tests: []string{"com.shop.OrderTest"}}, ArchitectureTests: []string{"ModularityTests"}}
	tester := reader
	tester.Name = "tester"
	task.Role = tester
	for attempt := 0; attempt < 2; attempt++ {
		runtime.llm = &scriptedLLM{responses: []llm.Response{calls(call("1", "who", `{}`)), calls(call("2", "finish", `{"status":"done","summary":"x"}`))}}
		runtime.Run(context.Background(), task)
	}
	if len(seen) != 2 || seen[0].TaskID != "T2" || seen[0].Role != "tester" || seen[0].ExpectedTests[0] != "com.shop.OrderTest" ||
		seen[0].ArchitectureTests[0] != "ModularityTests" {
		t.Fatalf("seen: %+v", seen)
	}
	if seen[0].Counter == seen[1].Counter || seen[1].Counter.Count("who") != 1 {
		t.Error("every attempt has its own counter")
	}
}

// TestGuardsFollowTheCapabilities: the loop decides the guards from the
// role's capabilities, so the tools need not know the roles.
func TestGuardsFollowTheCapabilities(t *testing.T) {
	if coder := callInfo(Task{Role: Coder}); coder.OnlyPlannedTests || coder.MaxTestRuns != Coder.MaxTestRuns || Coder.MaxTestRuns != 5 {
		t.Errorf("a role that writes gets the run limit: %+v", coder)
	}
	if tester := callInfo(Task{Role: Tester}); !tester.OnlyPlannedTests || tester.MaxTestRuns != 0 {
		t.Errorf("a role that only runs tests gets the planned tests: %+v", tester)
	}
	if reading := callInfo(Task{Role: reader}); reading.OnlyPlannedTests || reading.MaxTestRuns != 0 {
		t.Errorf("a role without tests gets no guard: %+v", reading)
	}
}
