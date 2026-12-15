package agents

import (
	"context"
	"encoding/json"
	"strings"
	"testing"
	"time"

	"multi_agent/internal/llm"
	"multi_agent/internal/tools"
)

// testRunTool stands for run_tests: it answers with the given classes.
type testRunTool struct{ classes []tools.TestClass }

func (testRunTool) Name() string                 { return "run_tests" }
func (testRunTool) Description() string          { return "Runs tests." }
func (testRunTool) Capability() tools.Capability { return tools.CapabilityExecute }
func (testRunTool) Schema() tools.Schema         { return tools.Object(nil) }
func (t testRunTool) Call(ctx context.Context, args json.RawMessage) tools.Result {
	return tools.Result{Content: "3 tests (maven): 3 passed", Classes: t.classes, Seconds: 14.2}
}

func TestArchitectureTestRunIsACheck(t *testing.T) {
	tester := Role{Name: "tester", Instructions: "Test.", Capabilities: []tools.Capability{tools.CapabilityExecute}, Result: reader.Result}
	run := func(classes []tools.TestClass) (Outcome, *recordingTracer) {
		model := &scriptedLLM{responses: []llm.Response{
			calls(call("1", "run_tests", `{}`)),
			calls(call("2", "finish", `{"status":"done","summary":"x"}`)),
		}}
		tracer := &recordingTracer{}
		runtime := New(model, tools.NewCatalog(testRunTool{classes}))
		runtime.Tracer = tracer
		outcome := runtime.Run(context.Background(), Task{ID: "T2", Role: tester, Goal: "x", Budget: Budget{MaxSteps: 5},
			ArchitectureTests: []string{"ModularityTests"}})
		return outcome, tracer
	}

	outcome, tracer := run([]tools.TestClass{{Class: "com.x.ModularityTests", Tests: 3}})
	if len(outcome.ArchitectureChecks) != 1 {
		t.Fatalf("checks: %+v", outcome.ArchitectureChecks)
	}
	check := outcome.ArchitectureChecks[0]
	if check.Kind != CheckTests || check.Tests != 3 || check.Failed != 0 || check.Mixed || check.Duration != 14200*time.Millisecond {
		t.Errorf("check: %+v", check)
	}
	if !strings.Contains(strings.Join(tracer.events, "\n"), "check T2 tester tests run_tests mixed=false") {
		t.Errorf("the tracer got: %v", tracer.events)
	}

	mixed, _ := run([]tools.TestClass{{Class: "com.x.ModularityTests", Tests: 3}, {Class: "com.x.OrderTest", Tests: 5, Failed: 1}})
	if len(mixed.ArchitectureChecks) != 1 || !mixed.ArchitectureChecks[0].Mixed || mixed.ArchitectureChecks[0].Failed != 0 {
		t.Errorf("a mixed run: %+v", mixed.ArchitectureChecks)
	}
	other, _ := run([]tools.TestClass{{Class: "com.x.OrderTest", Tests: 5}})
	if len(other.ArchitectureChecks) != 0 {
		t.Errorf("a run without the architecture test is no check: %+v", other.ArchitectureChecks)
	}
}
