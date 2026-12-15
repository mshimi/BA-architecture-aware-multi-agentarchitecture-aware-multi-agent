package manager

import (
	"context"
	"encoding/json"
	"slices"
	"strings"
	"testing"

	"multi_agent/internal/agents"
	"multi_agent/internal/orchestration"
)

// fakeProject is a project with the given files (manager.Project); the
// real one is the workspace adapter in cmd/agentic-se.
type fakeProject struct {
	files map[string]bool
	java  bool
}

func (p fakeProject) Java() bool { return p.java }

func (p fakeProject) IsFile(path string) (bool, string) {
	if strings.HasPrefix(path, "../") {
		return false, "leads outside the project"
	}
	return p.files[path], ""
}

// javaProject is a small Maven project with one source file.
func javaProject(t *testing.T) Project {
	t.Helper()
	return fakeProject{files: map[string]bool{"pom.xml": true, "src/main/java/com/shop/A.java": true}, java: true}
}

// planWith is a plan with one coder task with the given facts and expected
// output, and a tester task after it.
func planWith(facts, expected string) string {
	return `{"interpretation":"x","modules":[],"tasks":[` +
		`{"id":"T1","role":"coder","goal":"a","facts":` + facts + `,"expected_output":` + expected + `},` +
		`{"id":"T2","role":"tester","goal":"b","depends_on":["T1"],"facts":{"files":[]},"expected_output":{"tests":["com.shop.ATest"],"modularity_tests":true}}]}`
}

var roles = map[string]bool{"coder": true, "tester": true}

func TestPlanWithoutFactsIsRefused(t *testing.T) {
	message := checkPlan(roles, nil, nil, orchestration.Policy{})(json.RawMessage(planWith(`{"files":[]}`, `{"tests":[]}`)))
	if !strings.Contains(message, "T1: list the files the coder will change in facts.files") {
		t.Errorf("got %q", message)
	}
}

func TestSimpleTestNameIsRefused(t *testing.T) {
	message := checkPlan(roles, nil, nil, orchestration.Policy{})(json.RawMessage(planWith(`{"files":[{"path":"A.java","role":"edit"}]}`,
		`{"tests":["LocaleSyncEndpointTest"]}`)))
	if !strings.Contains(message, `T1.expected_output.tests[0] "LocaleSyncEndpointTest": give the fully qualified class name`) {
		t.Errorf("got %q", message)
	}
	ok := checkPlan(roles, nil, nil, orchestration.Policy{})(json.RawMessage(planWith(`{"files":[{"path":"A.java","role":"edit"}],"tests_reaching":["com.shop.ATest#places"]}`,
		`{"tests":["com.shop.ATest"]}`)))
	if ok != "" {
		t.Errorf("fully qualified names are fine: %q", ok)
	}
}

func TestArchitectureTestBySimpleNameIsFolded(t *testing.T) {
	plan := planWith(`{"files":[{"path":"A.java","role":"edit"}],"tests_reaching":["ModularityTests"]}`,
		`{"tests":["com.shop.ATest","ModularityTests"],"modularity_tests":false}`)
	if message := checkPlan(roles, nil, []string{"ModularityTests"}, orchestration.Policy{})(json.RawMessage(plan)); message != "" {
		t.Fatalf("the architecture test by its simple name is fine: %q", message)
	}
	var response PlanResponse
	json.Unmarshal([]byte(plan), &response)
	expected := response.normalized([]string{"ModularityTests"}).Tasks[0].ExpectedOutput
	if !slices.Equal(expected.Tests, []string{"com.shop.ATest"}) || !expected.ModularityTests {
		t.Errorf("folded: %+v", expected)
	}
}

func TestPlanPathsAreCheckedAgainstTheProject(t *testing.T) {
	workspace := javaProject(t)
	check := checkPlan(roles, workspace, nil, orchestration.Policy{})
	tests := []struct {
		files string
		want  string
	}{
		{`[{"path":"src/main/java/com/shop/B.java","role":"edit"}]`, "T1.facts.files[0].path does not exist: src/main/java/com/shop/B.java"},
		{`[{"path":"src/main/java/com/shop/A.java","role":"new"}]`, "T1.facts.files[0].path exists already: src/main/java/com/shop/A.java; use role edit"},
		{`[{"path":"src/main/java/com/shop/A.java","role":"move"}]`, "T1.facts.files[0].to is missing for a move"},
		{`[{"path":"src/main/java/com/shop/A.java","role":"move","to":"src/main/java/com/shop/A.java"}]`, "T1.facts.files[0].to exists already"},
		{`[{"path":"src/main/java/com/shop/A.java","role":"edit","to":"x/A.java"}]`, "T1.facts.files[0].to is only for a move"},
		{`[{"path":"Order.java (delete)","role":"delete"}]`, `T1.facts.files[0].path "Order.java (delete)" is not a plain path`},
		{`[{"path":"A.java,B.java","role":"edit"}]`, `T1.facts.files[0].path "A.java,B.java" holds more than one path; give one path per entry`},
		{`[{"path":"../outside/A.java","role":"edit"}]`, "outside the project"},
		{`[{"path":"./src/main/java/com/shop/A.java","role":"edit"},{"path":"src/main/java/com/shop/B.java","role":"new"},` +
			`{"path":"src/main/java/com/shop/A.java","role":"move","to":"src/main/java/com/other/A.java"}]`, ""},
	}
	for _, test := range tests {
		got := check(json.RawMessage(planWith(`{"files":`+test.files+`}`, `{"tests":[]}`)))
		if (test.want == "" && got != "") || (test.want != "" && !strings.Contains(got, test.want)) {
			t.Errorf("%s: want %q, got %q", test.files, test.want, got)
		}
	}
}

func TestEveryProblemAtOnce(t *testing.T) {
	got := checkPlan(roles, javaProject(t), nil, orchestration.Policy{})(json.RawMessage(planWith(
		`{"files":[{"path":"src/main/java/com/shop/B.java","role":"edit"},{"path":"src/main/java/com/shop/A.java","role":"new"}]}`,
		`{"tests":["ATest"]}`)))
	for _, want := range []string{"files[0].path does not exist", "files[1].path exists already", "expected_output.tests[0]"} {
		if !strings.Contains(got, want) {
			t.Errorf("missing %q in %q", want, got)
		}
	}
}

func TestGoProjectsNeedNoQualifiedTests(t *testing.T) {
	workspace := fakeProject{files: map[string]bool{"go.mod": true, "a.go": true}}
	message := checkPlan(roles, workspace, nil, orchestration.Policy{})(json.RawMessage(planWith(`{"files":[{"path":"a.go","role":"edit"}]}`, `{"tests":["TestPlace"]}`)))
	if message != "" {
		t.Errorf("Go test functions have no package form: %q", message)
	}
}

func TestTesterNamesItsTests(t *testing.T) {
	plan := `{"interpretation":"x","modules":[],"tasks":[` + coderTask + `,` +
		`{"id":"T2","role":"tester","goal":"b","depends_on":["T1"],"facts":{"files":[]},"expected_output":{"tests":[],"modularity_tests":false}}]}`
	if message := checkPlan(roles, nil, nil, orchestration.Policy{})(json.RawMessage(plan)); !strings.Contains(message, "T2: name the tests the tester runs") {
		t.Errorf("got %q", message)
	}
}

func TestValidPlanCarriesFacts(t *testing.T) {
	runner := &fakeRunner{outcomes: []agents.Outcome{planned(twoTasks)}}
	executor := &fakeExecutor{runs: []orchestration.Run{runWith(orchestration.RunSucceeded, coderDone, testsPassed)}, roles: workerRoles}
	report := New(runner, executor, DefaultConfig).Handle(context.Background(), UserTask{Description: "Add DESK."})
	if report.Status != StatusDone {
		t.Fatalf("got %+v", report)
	}
	coder := executor.plans[0].Tasks[0]
	want := agents.Facts{Files: []agents.FileFact{{Path: "CirculationDesk.java", Role: "edit"}}, Callers: []string{}, NamedInterfaces: []string{},
		TestsReaching: []string{"com.lib.CirculationDeskTest"}}
	if !factsEqual(coder.Facts, want) || !slices.Equal(coder.ExpectedOutput.Tests, []string{"com.lib.CirculationDeskTest"}) {
		t.Errorf("coder task: %+v %+v", coder.Facts, coder.ExpectedOutput)
	}
	if tester := executor.plans[0].Tasks[1]; !tester.ExpectedOutput.ModularityTests {
		t.Errorf("tester task: %+v", tester.ExpectedOutput)
	}
}

func TestPlanLevelListsAreDerivedFromTheFacts(t *testing.T) {
	plan := `{"interpretation":"x","modules":[],"tasks":[{"id":"T1","role":"coder","goal":"a",` +
		`"facts":{"files":[{"path":"./src/A.java","role":"move","to":"src/b/A.java"},{"path":"src/C.java","role":"edit"}]},` +
		`"expected_output":{"tests":["com.shop.ATest","ModularityTests"]}}]}`
	var response PlanResponse
	json.Unmarshal([]byte(plan), &response)
	normalized := response.normalized([]string{"ModularityTests"})
	if !slices.Equal(normalized.Impact.Files, []string{"src/A.java", "src/b/A.java", "src/C.java"}) || !slices.Equal(normalized.Impact.Tests, []string{"com.shop.ATest"}) {
		t.Errorf("impact: %+v", normalized.Impact)
	}
	if normalized.Tasks[0].Facts.Files[0].Path != "src/A.java" {
		t.Errorf("paths are normalized: %+v", normalized.Tasks[0].Facts.Files)
	}
}

func factsEqual(a, b agents.Facts) bool {
	return slices.Equal(a.Files, b.Files) && slices.Equal(a.Callers, b.Callers) &&
		slices.Equal(a.NamedInterfaces, b.NamedInterfaces) && slices.Equal(a.TestsReaching, b.TestsReaching)
}

func TestTwoCodersAreRefused(t *testing.T) {
	plan := `{"interpretation":"x","modules":[],"tasks":[` + coderTask + `,` +
		`{"id":"T2","role":"coder","goal":"b","facts":{"files":[{"path":"B.java","role":"edit"}]},"expected_output":{"tests":[]}},` +
		`{"id":"T3","role":"tester","goal":"c","depends_on":["T1","T2"],"facts":{"files":[]},"expected_output":{"modularity_tests":true}}]}`
	message := checkPlan(roles, nil, nil, orchestration.Policy{FixedTeam: true})(json.RawMessage(plan))
	if !strings.Contains(message, "plan one coder task and one tester task that depends on it; you planned 2 coder tasks") {
		t.Errorf("got %q", message)
	}
	// The manager's role checks G1 when the orchestrator's policy has it.
	role := New(nil, &fakeExecutor{roles: workerRoles}, DefaultConfig).role()
	if message := role.Check(json.RawMessage(plan)); !strings.Contains(message, "you planned 2 coder tasks") {
		t.Errorf("the manager's role: %q", message)
	}
}
