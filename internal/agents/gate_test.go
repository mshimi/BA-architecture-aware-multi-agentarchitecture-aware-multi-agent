package agents

import (
	"context"
	"encoding/json"
	"errors"
	"slices"
	"strings"
	"testing"

	"multi_agent/internal/llm"
	"multi_agent/internal/tools"
)

// fakeGate answers the checks in order, one result per check; the last
// one answers every later check.
type fakeGate struct {
	answers []tools.GateResult
	err     error
	checks  int
}

func (f *fakeGate) Check(ctx context.Context) (tools.GateResult, error) {
	f.checks++
	if f.err != nil {
		return tools.GateResult{}, f.err
	}
	if len(f.answers) == 0 {
		return tools.GateResult{}, nil
	}
	return f.answers[min(f.checks, len(f.answers))-1], nil
}

// namedTool is a tool with a name and a capability that answers "done".
type namedTool struct {
	name       string
	capability tools.Capability
	fails      bool
}

func (n namedTool) Name() string                 { return n.name }
func (n namedTool) Description() string          { return "A tool." }
func (n namedTool) Capability() tools.Capability { return n.capability }
func (n namedTool) Schema() tools.Schema         { return tools.Object(nil) }
func (n namedTool) Call(ctx context.Context, args json.RawMessage) tools.Result {
	if n.fails {
		return tools.ErrorResult("the patch does not apply")
	}
	return tools.Result{Content: "done"}
}

var gateCoder = Role{
	Name:         "coder",
	Instructions: "Code.",
	Capabilities: []tools.Capability{tools.CapabilityRead, tools.CapabilityArchitecture, tools.CapabilityWrite},
	Result:       reader.Result,
}

// gateRun runs one tool call and finish, and returns the tool's answer and
// the outcome.
func gateRun(t *testing.T, gate ArchitectureGate, afterWrites bool, tool namedTool) (string, Outcome) {
	t.Helper()
	model := &scriptedLLM{responses: []llm.Response{
		calls(call("1", tool.name, `{}`)),
		calls(call("2", "finish", `{"status":"done","summary":"x"}`)),
	}}
	runtime := New(model, tools.NewCatalog(tool))
	runtime.Gate, runtime.GateAfterWrites = gate, afterWrites
	outcome := runtime.Run(context.Background(), Task{ID: "T1", Role: gateCoder, Goal: "x", Budget: Budget{MaxSteps: 5}})
	return model.requests[1].Messages[2].ToolResults[0].Content, outcome
}

var applyPatch = namedTool{name: "apply_patch", capability: tools.CapabilityWrite}
var riViolations = namedTool{name: "ri_violations", capability: tools.CapabilityArchitecture}

// oneEdgeIntroduced is a check that found one new cyclic edge a → b, which
// closed the cycle group a, b.
var oneEdgeIntroduced = tools.GateResult{
	Violations: []string{"cycle: a: cycle between modules a, b, e.g. a -> b -> a"},
	Groups:     []string{"cycle between modules a, b, e.g. a -> b -> a"},
	Edges:      tools.GateDiff{Introduced: []string{"a → b"}},
}

const zeros = "0 remaining, 0 resolved, 0 introduced"

func TestGateAppendsCheckAfterWrite(t *testing.T) {
	gate := &fakeGate{answers: []tools.GateResult{oneEdgeIntroduced}}
	answer, outcome := gateRun(t, gate, true, applyPatch)
	want := "done\nmodule rules: cyclic edges: 0 remaining, 0 resolved, 1 introduced; other rules: " + zeros + "\n" +
		"introduced by your change:\n- cyclic edge a → b\n" +
		"cycle groups now:\n- cycle between modules a, b, e.g. a -> b -> a\n" +
		"fix it before you go on."
	if answer != want {
		t.Errorf("got:\n%s\nwant:\n%s", answer, want)
	}
	if len(outcome.ArchitectureChecks) != 1 || outcome.ArchitectureChecks[0].Trigger != "apply_patch" || outcome.ArchitectureChecks[0].Step != 1 {
		t.Errorf("checks: %+v", outcome.ArchitectureChecks)
	}
	check := outcome.ArchitectureChecks[0]
	if !slices.Equal(check.Introduced, []string{"cyclic edge a → b"}) || check.Existing != 0 || !slices.Equal(check.Groups, oneEdgeIntroduced.Groups) {
		t.Errorf("check: %+v", check)
	}
}

// TestGateIgnoresExistingViolations: a rule the run started with is
// remaining, and a write that leaves it so is not told to fix anything.
func TestGateIgnoresExistingViolations(t *testing.T) {
	remaining := tools.GateResult{Violations: []string{"x"}, Rules: tools.GateDiff{Remaining: 1}}
	gate := &fakeGate{answers: []tools.GateResult{remaining}}
	want := "done\nmodule rules: cyclic edges: " + zeros + "; other rules: 1 remaining, 0 resolved, 0 introduced\ncycle groups now: none"
	if answer, _ := gateRun(t, gate, true, applyPatch); answer != want {
		t.Errorf("after a write: %q", answer)
	}
	want = "done\nmodule rules since the run started: cyclic edges: " + zeros + "; other rules: 1 remaining, 0 resolved, 0 introduced\ncycle groups now: none"
	if answer, _ := gateRun(t, gate, true, riViolations); answer != want {
		t.Errorf("explicit: %q", answer)
	}
}

// TestGateLineShowsResolvedEdges: a write that removed one dependency of
// the square A↔B, A↔C resolves two cyclic edges; the line says so and names
// the group that is left, without an order to fix anything.
func TestGateLineShowsResolvedEdges(t *testing.T) {
	result := tools.GateResult{
		Groups: []string{"cycle between modules A, C, e.g. A -> C -> A"},
		Edges:  tools.GateDiff{Remaining: 2, Resolved: 2},
	}
	want := "module rules: cyclic edges: 2 remaining, 2 resolved, 0 introduced; other rules: " + zeros + "\n" +
		"cycle groups now:\n- cycle between modules A, C, e.g. A -> C -> A"
	if got := gateLine(result); got != want {
		t.Errorf("got:\n%s\nwant:\n%s", got, want)
	}
}

func TestGateDiffWithoutGateCondition(t *testing.T) {
	gate := &fakeGate{answers: []tools.GateResult{oneEdgeIntroduced}}
	if answer, outcome := gateRun(t, gate, false, applyPatch); answer != "done" || len(outcome.ArchitectureChecks) != 0 {
		t.Errorf("without the gate condition a write is not checked: %q", answer)
	}
	answer, outcome := gateRun(t, gate, false, riViolations)
	want := "done\nmodule rules since the run started: cyclic edges: 0 remaining, 0 resolved, 1 introduced; other rules: " + zeros + "\n" +
		"introduced since the run started:\n- cyclic edge a → b\n" +
		"cycle groups now:\n- cycle between modules a, b, e.g. a -> b -> a"
	if answer != want || len(outcome.ArchitectureChecks) != 1 {
		t.Errorf("an explicit ri_violations is:\n%s\nwant:\n%s", answer, want)
	}
}

func TestNoGateNoCheck(t *testing.T) {
	if answer, outcome := gateRun(t, nil, true, applyPatch); answer != "done" || len(outcome.ArchitectureChecks) != 0 {
		t.Errorf("no gate: %q", answer)
	}
}

func TestGateErrorKeepsTheWrite(t *testing.T) {
	gate := &fakeGate{err: errors.New("cannot parse Foo.java")}
	answer, outcome := gateRun(t, gate, true, applyPatch)
	if answer != "done\nmodule rules: check failed (cannot parse Foo.java); run build_validate" || outcome.ArchitectureChecks[0].Error == "" {
		t.Errorf("got %q", answer)
	}
	failing := namedTool{name: "apply_patch", capability: tools.CapabilityWrite, fails: true}
	if answer, _ := gateRun(t, &fakeGate{}, true, failing); strings.Contains(answer, "module rules") {
		t.Errorf("a write that failed is not checked: %q", answer)
	}
}

// TestRepairSeesFirstAttemptsViolation: the gate's start is the run's, so
// a violation the first coder introduced is still "introduced" for the
// coder of the repair.
func TestRepairSeesFirstAttemptsViolation(t *testing.T) {
	gate := &fakeGate{answers: []tools.GateResult{oneEdgeIntroduced, oneEdgeIntroduced}}
	gateRun(t, gate, true, applyPatch) // the first coder
	answer, _ := gateRun(t, gate, true, riViolations)
	if !strings.Contains(answer, "cyclic edges: 0 remaining, 0 resolved, 1 introduced") || !strings.Contains(answer, "- cyclic edge a → b") {
		t.Errorf("the repair coder: %q", answer)
	}
}

func TestGateNoteInTheDescription(t *testing.T) {
	model := &scriptedLLM{responses: []llm.Response{calls(call("1", "finish", `{"status":"done","summary":"x"}`))}}
	runtime := New(model, tools.NewCatalog(riViolations))
	runtime.Gate, runtime.GateAfterWrites = &fakeGate{}, true
	runtime.Run(context.Background(), Task{ID: "T1", Role: gateCoder, Goal: "x", Budget: Budget{MaxSteps: 2}})
	if description := model.requests[0].Tools[0].Description; !strings.HasSuffix(description, gateNote) {
		t.Errorf("description: %q", description)
	}
}

// TestEveryRoleGetsTheQueryLine: the manager planning a repair and the
// tester giving its verdict see what the team introduced, and their calls
// are recorded as checks, so the audit trail has no hole there.
func TestEveryRoleGetsTheQueryLine(t *testing.T) {
	for _, name := range []string{"manager", "tester"} {
		role := Role{Name: name, Instructions: "Check.", Capabilities: []tools.Capability{tools.CapabilityRead, tools.CapabilityArchitecture}, Result: reader.Result}
		model := &scriptedLLM{responses: []llm.Response{
			calls(call("1", "ri_violations", `{}`)),
			calls(call("2", "finish", `{"status":"done","summary":"x"}`)),
		}}
		runtime := New(model, tools.NewCatalog(riViolations))
		runtime.Gate = &fakeGate{answers: []tools.GateResult{oneEdgeIntroduced}}
		outcome := runtime.Run(context.Background(), Task{ID: "T", Role: role, Goal: "x", Budget: Budget{MaxSteps: 5}})
		answer := model.requests[1].Messages[2].ToolResults[0].Content
		if !strings.HasPrefix(answer, "done\nmodule rules since the run started: cyclic edges: 0 remaining, 0 resolved, 1 introduced") ||
			len(outcome.ArchitectureChecks) != 1 || outcome.ArchitectureChecks[0].Trigger != "ri_violations" {
			t.Errorf("%s: %q, checks %+v", name, answer, outcome.ArchitectureChecks)
		}
	}
}

// TestGateLineForSeveralViolations: an edge and a rule introduced at once
// are both listed, the edge named for what it is, and the order says "them".
func TestGateLineForSeveralViolations(t *testing.T) {
	result := tools.GateResult{
		Edges: tools.GateDiff{Introduced: []string{"a → b"}},
		Rules: tools.GateDiff{Introduced: []string{"internal_access: payment → order"}},
	}
	want := "module rules: cyclic edges: 0 remaining, 0 resolved, 1 introduced; other rules: 0 remaining, 0 resolved, 1 introduced\n" +
		"introduced by your change:\n- cyclic edge a → b\n- internal_access: payment → order\n" +
		"cycle groups now: none\n" +
		"fix them before you go on."
	if got := gateLine(result); got != want {
		t.Errorf("got:\n%s\nwant:\n%s", got, want)
	}
}
