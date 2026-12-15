package manager

import (
	"context"
	"encoding/json"
	"slices"
	"strings"
	"testing"

	"multi_agent/internal/agents"
	"multi_agent/internal/llm"
	"multi_agent/internal/orchestration"
	"multi_agent/internal/tools"
)

// fakeRunner hands out the prepared planning outcomes in order and keeps
// the tasks it got.
type fakeRunner struct {
	outcomes []agents.Outcome
	tasks    []agents.Task
}

func (f *fakeRunner) Run(ctx context.Context, task agents.Task) agents.Outcome {
	f.tasks = append(f.tasks, task)
	return f.outcomes[len(f.tasks)-1]
}

// fakeExecutor hands out the prepared runs in order and keeps the plans.
type fakeExecutor struct {
	runs     []orchestration.Run
	plans    []orchestration.ExecutionPlan
	roles    []agents.Role
	prepares bool
}

func (f *fakeExecutor) Run(ctx context.Context, plan orchestration.ExecutionPlan) (orchestration.Run, error) {
	f.plans = append(f.plans, plan)
	run := f.runs[len(f.plans)-1]
	run.Plan = plan
	return run, nil
}

func (f *fakeExecutor) Roles() map[string]agents.Role {
	roles := map[string]agents.Role{}
	for _, role := range f.roles {
		roles[role.Name] = role
	}
	return roles
}

func (f *fakeExecutor) Policy() orchestration.Policy { return orchestration.DefaultPolicy }

func (f *fakeExecutor) PreparesContext() bool { return f.prepares }

func planned(plan string) agents.Outcome {
	return agents.Outcome{Status: agents.StatusFinished, Result: json.RawMessage(plan), Steps: 3, Usage: llm.Usage{InputTokens: 1000, OutputTokens: 100}}
}

const twoTasks = `{"interpretation":"Add a constant DESK.","modules":["borrow"],"files":["CirculationDesk.java"],
	"tasks":[{"id":"T1","role":"coder","goal":"Add DESK.","context":"borrow module",
	          "facts":{"files":[{"path":"CirculationDesk.java","role":"edit"}],"callers":[],"named_interfaces":[],"tests_reaching":["com.lib.CirculationDeskTest"]},
	          "expected_output":{"tests":["com.lib.CirculationDeskTest"],"modularity_tests":false}},
	         {"id":"T2","role":"tester","goal":"Run the desk tests.","depends_on":["T1"],
	          "facts":{"files":[],"callers":[],"named_interfaces":[],"tests_reaching":[]},
	          "expected_output":{"tests":["com.lib.CirculationDeskTest"],"modularity_tests":true}}]}`

// runWith is a run whose tasks ended with the given results.
func runWith(status orchestration.RunStatus, results ...string) orchestration.Run {
	run := orchestration.Run{ID: "run", Status: status, Usage: llm.Usage{InputTokens: 5000, OutputTokens: 500}}
	ids := []string{"T1", "T2"}
	roles := []string{"coder", "tester"}
	for i, result := range results {
		task := orchestration.TaskRun{ID: ids[i], Role: roles[i], State: orchestration.TaskSucceeded,
			Outcome: &agents.Outcome{Status: agents.StatusFinished, Result: json.RawMessage(result)}}
		// In a run that did not succeed, the last task failed.
		if status != orchestration.RunSucceeded && i == len(results)-1 {
			task.State = orchestration.TaskFailed
			task.Reason = "the worker ended with out_of_steps after 25 steps"
		}
		run.Tasks = append(run.Tasks, task)
	}
	return run
}

var (
	coderDone    = `{"status":"done","summary":"Added DESK.","changed_files":["CirculationDesk.java"]}`
	testsPassed  = `{"status":"passed","summary":"ok","tests_run":["CirculationDeskTest"]}`
	testsFailed  = `{"status":"failed","summary":"one failed","tests_run":["CirculationDeskTest"],"failures":["CirculationDeskTest#places: expected 1 but was 2"]}`
	workerRoles  = []agents.Role{agents.Coder, agents.Tester}
	riCapability = tools.CapabilityRepositoryIntelligence
)

func TestHandleDone(t *testing.T) {
	runner := &fakeRunner{outcomes: []agents.Outcome{planned(twoTasks)}}
	executor := &fakeExecutor{runs: []orchestration.Run{runWith(orchestration.RunSucceeded, coderDone, testsPassed)}, roles: workerRoles}
	manager := New(runner, executor, DefaultConfig)
	var shown []PlanResponse
	manager.OnPlan = func(plan PlanResponse) { shown = append(shown, plan) }

	report := manager.Handle(context.Background(), UserTask{ID: "U1", Description: "Add a constant DESK to CirculationDesk."})
	if report.Status != StatusDone || len(report.Plans) != 1 || len(report.Runs) != 1 || len(shown) != 1 {
		t.Fatalf("got %+v", report)
	}
	if report.Usage.InputTokens != 6000 || report.Usage.OutputTokens != 600 {
		t.Errorf("manager and workers together: %+v", report.Usage)
	}
	plan := executor.plans[0]
	if plan.Summary != "Add a constant DESK." || plan.Tasks[1].DependsOn[0] != "T1" || plan.Tasks[0].Context != "borrow module" {
		t.Errorf("the execution plan: %+v", plan)
	}

	// The planning task: the user's task and the roles with their limits;
	// the manager's role reads and asks the Repository Intelligence only.
	task := runner.tasks[0]
	if !strings.Contains(task.Goal, "User task: Add a constant DESK to CirculationDesk.") ||
		!strings.Contains(task.Goal, "- coder: Changes the production code") || !strings.Contains(task.Goal, "At most 40 model calls per task.") {
		t.Errorf("planning task:\n%s", task.Goal)
	}
	if !slices.Equal(task.Role.Capabilities, []tools.Capability{tools.CapabilityRead, riCapability, tools.CapabilityArchitecture}) || task.Budget.MaxSteps != 25 {
		t.Errorf("manager role: %+v %+v", task.Role.Capabilities, task.Budget)
	}
}

func TestHandlePlanningFails(t *testing.T) {
	runner := &fakeRunner{outcomes: []agents.Outcome{{Status: agents.StatusOutOfSteps, Steps: 25}}}
	report := New(runner, &fakeExecutor{roles: workerRoles}, DefaultConfig).Handle(context.Background(), UserTask{Description: "x"})
	if report.Status != StatusFailed || report.Problem != "the manager could not plan: it ended with out_of_steps after 25 steps" {
		t.Errorf("got %+v", report)
	}
}

func TestHandleRepairsFailedTests(t *testing.T) {
	repair := `{"interpretation":"Fix the failing test.","tasks":[{"id":"R1","role":"coder","goal":"Fix places."},{"id":"R2","role":"tester","goal":"Run again.","depends_on":["R1"]}]}`
	runner := &fakeRunner{outcomes: []agents.Outcome{planned(twoTasks), planned(repair)}}
	executor := &fakeExecutor{roles: workerRoles, runs: []orchestration.Run{
		runWith(orchestration.RunSucceeded, coderDone, testsFailed), // every task succeeded, but a test failed
		runWith(orchestration.RunSucceeded, coderDone, testsPassed),
	}}
	report := New(runner, executor, DefaultConfig).Handle(context.Background(), UserTask{Description: "Add DESK."})
	if report.Status != StatusDone || len(report.Plans) != 2 || len(report.Runs) != 2 || len(report.Planning) != 2 {
		t.Fatalf("got %+v", report)
	}
	goal := runner.tasks[1].Goal
	for _, want := range []string{"it is not done yet", "- T2 (tester) succeeded: Run the desk tests.", "expected 1 but was 2", "You can plan 0 more repair(s)"} {
		if !strings.Contains(goal, want) {
			t.Errorf("the repair task misses %q:\n%s", want, goal)
		}
	}
	if runner.tasks[1].ID != "repair-1" {
		t.Errorf("repair task ID: %s", runner.tasks[1].ID)
	}
}

// A failing test the team wrote itself is not a production failure: the
// run counts as done, the failure is reported, and no repair is planned.
func TestHandleIgnoresFailuresOfTheTeamsOwnTests(t *testing.T) {
	ownTestFails := `{"status":"failed","summary":"one failed","tests_run":["CirculationDeskTest","LocaleSyncGuestTest"],` +
		`"failures":["com.shop.LocaleSyncGuestTest#anonymousGets204: expected 204 but was 401"]}`
	runner := &fakeRunner{outcomes: []agents.Outcome{planned(twoTasks)}}
	executor := &fakeExecutor{roles: workerRoles, runs: []orchestration.Run{runWith(orchestration.RunSucceeded, coderDone, ownTestFails)}}
	config := DefaultConfig
	config.OwnFiles = func(ctx context.Context) []string { return []string{"src/test/java/com/shop/LocaleSyncGuestTest.java"} }
	report := New(runner, executor, config).Handle(context.Background(), UserTask{Description: "Add DESK."})
	if report.Status != StatusDone || len(report.Plans) != 1 || len(report.OwnTestFailures) != 1 {
		t.Fatalf("got %s %q, %d plans, own failures %v", report.Status, report.Problem, len(report.Plans), report.OwnTestFailures)
	}

	// The same failure in an existing test starts the repair.
	runner = &fakeRunner{outcomes: []agents.Outcome{planned(twoTasks), planned(twoTasks)}}
	executor = &fakeExecutor{roles: workerRoles, runs: []orchestration.Run{
		runWith(orchestration.RunSucceeded, coderDone, ownTestFails), runWith(orchestration.RunSucceeded, coderDone, testsPassed)}}
	config.OwnFiles = func(ctx context.Context) []string { return nil }
	report = New(runner, executor, config).Handle(context.Background(), UserTask{Description: "Add DESK."})
	if report.Status != StatusDone || len(report.Plans) != 2 || len(report.OwnTestFailures) != 0 {
		t.Errorf("got %s, %d plans, own failures %v", report.Status, len(report.Plans), report.OwnTestFailures)
	}
}

func TestTestClass(t *testing.T) {
	for failure, want := range map[string]string{
		"com.shop.OrderTest#places: expected 2 but was 3": "OrderTest",
		"OrderTest: compilation failed":                   "OrderTest",
		"OrderTest#places":                                "OrderTest",
		"OrderTest failed":                                "OrderTest",
	} {
		if got := testClass(failure); got != want {
			t.Errorf("testClass(%q) = %q, want %q", failure, got, want)
		}
	}
}

func TestHandleStopsAfterTheRepairs(t *testing.T) {
	runner := &fakeRunner{outcomes: []agents.Outcome{planned(twoTasks), planned(twoTasks)}}
	executor := &fakeExecutor{roles: workerRoles, runs: []orchestration.Run{
		runWith(orchestration.RunIncomplete, coderDone, testsPassed),
		runWith(orchestration.RunIncomplete, coderDone, testsPassed),
	}}
	report := New(runner, executor, DefaultConfig).Handle(context.Background(), UserTask{Description: "x"})
	if report.Status != StatusFailed || !strings.HasPrefix(report.Problem, "not done after 1 repair(s): T2 failed (the worker ended with out_of_steps") {
		t.Errorf("got %s: %s", report.Status, report.Problem)
	}
}

func TestCheckPlan(t *testing.T) {
	check := checkPlan(map[string]bool{"coder": true, "tester": true}, nil, nil, orchestration.Policy{})
	tests := []struct {
		plan string
		want string
	}{
		{twoTasks, ""},
		{`{"interpretation":"x","tasks":[],"unresolved_questions":["Which?"]}`, ""},
		{`{"interpretation":"x","tasks":[]}`, "plan at least one task"},
		{`{"interpretation":"x","tasks":[{"id":"T1","role":"coder","goal":"a","depends_on":["T2"],"facts":{"files":[{"path":"A.java","role":"edit"}]}},{"id":"T2","role":"tester","goal":"b","depends_on":["T1"],"expected_output":{"modularity_tests":true}}]}`, "in a circle"},
		{`{"interpretation":"x","tasks":[{"id":"T1","role":"coder","goal":"a","depends_on":["T9"],"facts":{"files":[{"path":"A.java","role":"edit"}]}}]}`, "T1 depends on T9, which is not in the plan"},
	}
	for _, test := range tests {
		got := check(json.RawMessage(test.plan))
		if (test.want == "" && got != "") || (test.want != "" && !strings.Contains(got, test.want)) {
			t.Errorf("want %q, got %q", test.want, got)
		}
	}
	// The schema only lets the model name the worker roles.
	schema := planSchema([]string{"tester", "coder"})
	if message := tools.Validate(schema, json.RawMessage(`{"interpretation":"x","tasks":[{"id":"T1","role":"designer","goal":"a"}]}`)); !strings.Contains(message, "tasks[0].role must be one of: coder, tester") {
		t.Errorf("schema: %q", message)
	}
}

func TestBaselineMode(t *testing.T) {
	roles := RolesFor(ModeBaseline, false, agents.Coder, agents.Tester)
	for _, role := range roles {
		if slices.Contains(role.Capabilities, riCapability) || !slices.Contains(role.Capabilities, tools.CapabilityExecute) {
			t.Errorf("%s in the baseline: %v", role.Name, role.Capabilities)
		}
	}
	for _, role := range roles {
		writes := slices.Contains(role.Capabilities, tools.CapabilityWrite)
		if writes != (role.Name == "coder") {
			t.Errorf("%s writes: %v; the coder writes, the tester does not", role.Name, writes)
		}
	}
	if !slices.Contains(agents.Coder.Capabilities, riCapability) {
		t.Error("RolesFor must not change the roles it got")
	}

	config := DefaultConfig
	config.Mode = ModeBaseline
	runner := &fakeRunner{outcomes: []agents.Outcome{planned(twoTasks)}}
	executor := &fakeExecutor{roles: roles, runs: []orchestration.Run{runWith(orchestration.RunSucceeded, coderDone, testsPassed)}}
	report := New(runner, executor, config).Handle(context.Background(), UserTask{Description: "x"})
	if report.Status != StatusDone || slices.Contains(runner.tasks[0].Role.Capabilities, riCapability) || report.Mode != ModeBaseline {
		t.Errorf("the baseline manager may not ask the RI: %+v, %+v", report.Status, runner.tasks[0].Role.Capabilities)
	}

	// Workers with the RI in the baseline would mix the conditions.
	mixed := New(&fakeRunner{}, &fakeExecutor{roles: workerRoles}, config).Handle(context.Background(), UserTask{Description: "x"})
	if mixed.Status != StatusFailed || !strings.Contains(mixed.Problem, "has the Repository Intelligence in mode baseline") {
		t.Errorf("got %+v", mixed)
	}
}

// fixedContext prepares the same context for every task.
type fixedContext struct{ asked []string }

func (f *fixedContext) Prepare(ctx context.Context, role, task string) agents.PreparedContext {
	f.asked = append(f.asked, role+": "+task)
	return agents.PreparedContext{Text: "Types: CirculationDesk", Tokens: 6, SnapshotID: "snap-1"}
}

func TestPreparedContextForPlanning(t *testing.T) {
	provider := &fixedContext{}
	config := DefaultConfig
	config.Context = provider
	runner := &fakeRunner{outcomes: []agents.Outcome{planned(twoTasks)}}
	executor := &fakeExecutor{roles: workerRoles, prepares: true, runs: []orchestration.Run{runWith(orchestration.RunSucceeded, coderDone, testsPassed)}}
	report := New(runner, executor, config).Handle(context.Background(), UserTask{Description: "Add DESK to CirculationDesk."})
	if report.Status != StatusDone || runner.tasks[0].Context != "Types: CirculationDesk" {
		t.Errorf("planning context: %q", runner.tasks[0].Context)
	}
	if len(provider.asked) != 1 || provider.asked[0] != "manager: Add DESK to CirculationDesk." || len(report.Prepared) != 1 || report.Prepared[0].SnapshotID != "snap-1" {
		t.Errorf("asked %v, report %+v", provider.asked, report.Prepared)
	}

	// The baseline gets no prepared context, neither the manager nor the workers.
	config.Mode = ModeBaseline
	baselineRoles := RolesFor(ModeBaseline, false, agents.Coder, agents.Tester)
	for _, executor := range []*fakeExecutor{{roles: baselineRoles}, {roles: baselineRoles, prepares: true}} {
		withProvider := config
		if executor.prepares {
			withProvider.Context = nil
		}
		report := New(&fakeRunner{}, executor, withProvider).Handle(context.Background(), UserTask{Description: "x"})
		if report.Status != StatusFailed || !strings.Contains(report.Problem, "the baseline gets no prepared context") {
			t.Errorf("baseline with a context: %+v", report)
		}
	}
}

func TestPlanWrittenAsTextGetsAPreciseMessage(t *testing.T) {
	// The manager's first plan in the D2 baseline pilot run (trace seq 65):
	// Haiku wrote the rest of its call into "modules", so files, tests and
	// tasks were lost. The old message only said "tasks is required", and
	// the model tried six times.
	broken := `{"interpretation": "Move ProductApi and ProductDto to a new package.", ` +
		`"modules": "\n<item>catalog</item>\n<item>orders</item>\n</invoke>"}`
	message := tools.Validate(planSchema([]string{"coder", "tester"}), json.RawMessage(broken))
	for _, want := range []string{
		"Your call was written as text: modules holds tool-call markup",
		`"modules": ["catalog", "orders"]`,
		"tasks is required", "modules must be a list",
	} {
		if !strings.Contains(message, want) {
			t.Errorf("the message misses %q:\n%s", want, message)
		}
	}
}

// coderTask is a coder task with the typed part the schema asks for.
const coderTask = `{"id":"T1","role":"coder","goal":"a","facts":{"files":[{"path":"A.java","role":"edit"}],"callers":[],"named_interfaces":[],"tests_reaching":[]},` +
	`"expected_output":{"tests":[],"modularity_tests":false}}`

func TestPlanNeedsModulesButNotFilesAndTests(t *testing.T) {
	schema := planSchema([]string{"coder", "tester"})
	empty := `{"interpretation":"x","modules":[],"files":[],"tests":[],"tasks":[` + coderTask + `]}`
	if message := tools.Validate(schema, json.RawMessage(empty)); message != "" {
		t.Errorf("empty impact lists are fine: %s", message)
	}
	// Since v2.0.0 files and tests are optional: the tasks' facts count.
	withoutFiles := `{"interpretation":"x","modules":["m"],"tasks":[` + coderTask + `]}`
	if message := tools.Validate(schema, json.RawMessage(withoutFiles)); message != "" {
		t.Errorf("files and tests are optional: %s", message)
	}
	missing := `{"interpretation":"x","tasks":[` + coderTask + `]}`
	if message := tools.Validate(schema, json.RawMessage(missing)); message != "modules is required" {
		t.Errorf("got %q", message)
	}
}

func TestTaskNeedsFactsAndExpectedOutput(t *testing.T) {
	schema := planSchema([]string{"coder", "tester"})
	bare := `{"interpretation":"x","modules":[],"tasks":[{"id":"T1","role":"coder","goal":"a"}]}`
	message := tools.Validate(schema, json.RawMessage(bare))
	if !strings.Contains(message, "facts is required") || !strings.Contains(message, "expected_output is required") {
		t.Errorf("got %q", message)
	}
}

func TestPlanImpactIsFlat(t *testing.T) {
	flat := `{"interpretation":"x","modules":["catalog","orders"],"files":["ProductApi.java"],"tests":["ProductApiTests"],"tasks":[` + coderTask + `]}`
	schema := planSchema([]string{"coder", "tester"})
	if message := tools.Validate(schema, json.RawMessage(flat)); message != "" {
		t.Fatalf("the flat plan is refused: %s", message)
	}
	var plan PlanResponse
	if err := json.Unmarshal([]byte(flat), &plan); err != nil {
		t.Fatal(err)
	}
	if len(plan.Impact.Modules) != 2 || plan.Impact.Files[0] != "ProductApi.java" || plan.Impact.Tests[0] != "ProductApiTests" {
		t.Errorf("impact = %+v", plan.Impact)
	}
	nested := `{"interpretation":"x","impact":{"files":["ProductApi.java"]},"tasks":[{"id":"T1","role":"coder","goal":"a"}]}`
	if message := tools.Validate(schema, json.RawMessage(nested)); message == "" {
		t.Error("the old nested impact must be refused, so the model learns the flat form")
	}
}

func TestManagerIntelligenceMode(t *testing.T) {
	// Only the manager asks the RI: the workers lose it, the manager keeps it.
	roles := RolesFor(ModeManagerIntelligence, false, agents.Coder, agents.Tester)
	for _, role := range roles {
		if slices.Contains(role.Capabilities, riCapability) {
			t.Errorf("worker %s must not ask the RI in ri_manager", role.Name)
		}
	}
	if !slices.Contains(RolesFor(ModeRepositoryIntelligence, false, agents.Coder)[0].Capabilities, riCapability) {
		t.Error("in repository_intelligence the workers keep the RI")
	}

	config := DefaultConfig
	config.Mode = ModeManagerIntelligence
	prepared := &fixedContext{}
	config.Context = prepared
	runner := &fakeRunner{outcomes: []agents.Outcome{planned(twoTasks)}}
	executor := &fakeExecutor{roles: roles, runs: []orchestration.Run{runWith(orchestration.RunSucceeded, coderDone, testsPassed)}}
	report := New(runner, executor, config).Handle(context.Background(), UserTask{Description: "x"})
	if report.Status != StatusDone || !slices.Contains(runner.tasks[0].Role.Capabilities, riCapability) {
		t.Errorf("the manager asks the RI in ri_manager: %+v, %+v", report.Status, runner.tasks[0].Role.Capabilities)
	}
	if len(prepared.asked) != 1 || runner.tasks[0].Context == "" {
		t.Errorf("the manager gets a prepared context: asked %v, context %q", prepared.asked, runner.tasks[0].Context)
	}

	// Workers with the RI, or with prepared contexts, would mix the modes.
	withRI := New(&fakeRunner{}, &fakeExecutor{roles: []agents.Role{agents.Coder}}, config).Handle(context.Background(), UserTask{Description: "x"})
	if withRI.Status != StatusFailed || !strings.Contains(withRI.Problem, "in mode ri_manager") {
		t.Errorf("workers with the RI: %+v", withRI)
	}
	withContext := New(&fakeRunner{}, &fakeExecutor{roles: roles, prepares: true}, config).Handle(context.Background(), UserTask{Description: "x"})
	if withContext.Status != StatusFailed || !strings.Contains(withContext.Problem, "only the manager gets a prepared context") {
		t.Errorf("workers with prepared contexts: %+v", withContext)
	}
}
