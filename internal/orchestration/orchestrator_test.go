package orchestration

import (
	"context"
	"encoding/json"
	"fmt"
	"strings"
	"sync"
	"testing"
	"time"

	"multi_agent/internal/agents"
	"multi_agent/internal/llm"
)

var (
	reader = agents.Role{Name: "reader"}                                          // changes nothing: runs in parallel
	writer = agents.Role{Name: "writer", Capabilities: agents.Coder.Capabilities} // changes the project: runs alone
)

// fakeWorker hands out prepared outcomes, one per attempt of a task, and
// records the tasks it got and how many ran at the same time.
type fakeWorker struct {
	outcomes map[string][]agents.Outcome
	delay    time.Duration
	wait     bool // wait until the run is cancelled

	mutex    sync.Mutex
	tasks    []agents.Task
	attempts map[string]int
	running  int
	most     int
}

func (f *fakeWorker) Run(ctx context.Context, task agents.Task) agents.Outcome {
	f.mutex.Lock()
	f.tasks = append(f.tasks, task)
	if f.attempts == nil {
		f.attempts = map[string]int{}
	}
	attempt := f.attempts[task.ID]
	f.attempts[task.ID]++
	f.running++
	f.most = max(f.most, f.running)
	f.mutex.Unlock()

	if f.wait {
		<-ctx.Done()
	}
	time.Sleep(f.delay)

	f.mutex.Lock()
	f.running--
	f.mutex.Unlock()
	if f.wait {
		return agents.Outcome{TaskID: task.ID, Status: agents.StatusTimeout}
	}
	prepared := f.outcomes[task.ID]
	if len(prepared) == 0 {
		return finishedWith(task.ID, `{"status":"done","summary":"ok"}`)
	}
	return prepared[min(attempt, len(prepared)-1)]
}

func (f *fakeWorker) task(id string) agents.Task {
	for _, task := range f.tasks {
		if task.ID == id {
			return task
		}
	}
	return agents.Task{}
}

func finishedWith(id, result string) agents.Outcome {
	return agents.Outcome{TaskID: id, Status: agents.StatusFinished, Result: json.RawMessage(result),
		Usage: llm.Usage{InputTokens: 100, OutputTokens: 10}, Messages: []llm.Message{{Role: llm.RoleUser, Text: "task " + id}}}
}

// memoryStore keeps the saved runs.
type memoryStore struct{ saved []Run }

func (m *memoryStore) Save(run Run) error {
	m.saved = append(m.saved, run)
	return nil
}

func states(run Run) string {
	var list []string
	for _, task := range run.Tasks {
		list = append(list, task.ID+"="+string(task.State))
	}
	return strings.Join(list, " ")
}

func TestPlanValidation(t *testing.T) {
	roles := map[string]bool{"reader": true}
	tests := []struct {
		plan ExecutionPlan
		want string
	}{
		{ExecutionPlan{}, "the plan has no tasks"},
		{ExecutionPlan{Tasks: []PlannedTask{{ID: "T1", Role: "reader", Goal: "a"}, {ID: "T1", Role: "reader", Goal: "b"}}}, "the ID T1 is used twice"},
		{ExecutionPlan{Tasks: []PlannedTask{{ID: "T1", Role: "designer", Goal: "a"}}}, `T1: there is no role "designer"`},
		{ExecutionPlan{Tasks: []PlannedTask{{ID: "T1", Role: "reader"}}}, "T1 has no goal"},
		{ExecutionPlan{Tasks: []PlannedTask{{ID: "T1", Role: "reader", Goal: "a", DependsOn: []string{"T9"}}}}, "T1 depends on T9, which is not in the plan"},
		{ExecutionPlan{Tasks: []PlannedTask{{ID: "T1", Role: "reader", Goal: "a", DependsOn: []string{"T1"}}}}, "T1 depends on itself"},
		{ExecutionPlan{Tasks: []PlannedTask{
			{ID: "T1", Role: "reader", Goal: "a", DependsOn: []string{"T3"}},
			{ID: "T2", Role: "reader", Goal: "b", DependsOn: []string{"T1"}},
			{ID: "T3", Role: "reader", Goal: "c", DependsOn: []string{"T2"}},
		}}, "in a circle: T1 → T3 → T2 → T1"},
	}
	for _, test := range tests {
		err := test.plan.Validate(roles)
		if err == nil || !strings.Contains(err.Error(), test.want) {
			t.Errorf("want %q, got %v", test.want, err)
		}
	}
	worker := &fakeWorker{}
	if _, err := New(worker, []agents.Role{reader}, Policy{}, nil).Run(context.Background(), tests[2].plan); err == nil || len(worker.tasks) != 0 {
		t.Errorf("an invalid plan must not run: %v, %d tasks ran", err, len(worker.tasks))
	}
}

func TestRunInOrderWithEarlierResults(t *testing.T) {
	worker := &fakeWorker{outcomes: map[string][]agents.Outcome{
		"T1": {finishedWith("T1", `{"status":"done","summary":"changed Order","changed_files":["Order.java"]}`)},
	}}
	store := &memoryStore{}
	policy := Policy{Budgets: map[string]agents.Budget{"writer": {MaxSteps: 7, MaxTokens: 5000}}, DefaultBudget: agents.Budget{MaxSteps: 3}}
	plan := ExecutionPlan{Tasks: []PlannedTask{
		{ID: "T2", Role: "reader", Goal: "Check the change.", Context: "module order", DependsOn: []string{"T1"}},
		{ID: "T1", Role: "writer", Goal: "Change Order."},
	}}
	var events []string
	orchestrator := New(worker, []agents.Role{reader, writer}, policy, store)
	orchestrator.OnTask = func(task TaskRun) { events = append(events, task.ID+"="+string(task.State)) }

	run, err := orchestrator.Run(context.Background(), plan)
	if err != nil || run.Status != RunSucceeded || states(run) != "T2=succeeded T1=succeeded" {
		t.Fatalf("got %s %s %v", run.Status, states(run), err)
	}
	if strings.Join(events, " ") != "T1=running T1=succeeded T2=running T2=succeeded" {
		t.Errorf("events: %v", events)
	}
	if worker.tasks[0].ID != "T1" || worker.tasks[0].Budget.MaxSteps != 7 || worker.tasks[1].Budget.MaxSteps != 3 {
		t.Errorf("order or budgets: %+v", worker.tasks)
	}
	context := worker.task("T2").Context
	if !strings.HasPrefix(context, "module order\n\nResults of the tasks this one builds on:\n- T1 (writer): {\"status\":\"done\"") {
		t.Errorf("T2's context:\n%s", context)
	}
	if run.Usage.InputTokens != 200 || len(store.saved) < 5 || store.saved[len(store.saved)-1].Status != RunSucceeded {
		t.Errorf("usage %+v, %d saves", run.Usage, len(store.saved))
	}
}

func TestFailuresSkipTheirDependents(t *testing.T) {
	worker := &fakeWorker{outcomes: map[string][]agents.Outcome{
		"T1": {{TaskID: "T1", Status: agents.StatusOutOfSteps, Steps: 30}},
	}}
	plan := ExecutionPlan{Tasks: []PlannedTask{
		{ID: "T3", Role: "reader", Goal: "c", DependsOn: []string{"T2"}}, // listed before the task it needs
		{ID: "T1", Role: "reader", Goal: "a"},
		{ID: "T2", Role: "reader", Goal: "b", DependsOn: []string{"T1"}},
		{ID: "T4", Role: "reader", Goal: "d"},
	}}
	run, _ := New(worker, []agents.Role{reader}, Policy{Retries: 3}, nil).Run(context.Background(), plan)
	if run.Status != RunIncomplete || states(run) != "T3=skipped T1=failed T2=skipped T4=succeeded" {
		t.Fatalf("got %s %s", run.Status, states(run))
	}
	if run.Tasks[1].Attempts != 1 || run.Tasks[1].Reason != "the worker ended with out_of_steps after 30 steps" || run.Tasks[0].Reason != "T2 did not succeed" {
		t.Errorf("out of steps is not retried: %+v", run.Tasks)
	}
}

func TestBlockedResultFails(t *testing.T) {
	worker := &fakeWorker{outcomes: map[string][]agents.Outcome{
		"T1": {finishedWith("T1", `{"status":"blocked","summary":"OrderService is generated code"}`)},
	}}
	plan := ExecutionPlan{Tasks: []PlannedTask{{ID: "T1", Role: "writer", Goal: "a"}, {ID: "T2", Role: "reader", Goal: "b", DependsOn: []string{"T1"}}}}
	run, _ := New(worker, []agents.Role{reader, writer}, Policy{}, nil).Run(context.Background(), plan)
	if states(run) != "T1=failed T2=skipped" || run.Tasks[0].Reason != "the worker is blocked: OrderService is generated code" {
		t.Errorf("got %s, %q", states(run), run.Tasks[0].Reason)
	}
}

func TestRetryWhenTheModelCannotBeReached(t *testing.T) {
	unreachable := agents.Outcome{TaskID: "T1", Status: agents.StatusFailed, Error: "anthropic: 529 overloaded_error: Overloaded"}
	plan := ExecutionPlan{Tasks: []PlannedTask{{ID: "T1", Role: "reader", Goal: "a"}}}

	worker := &fakeWorker{outcomes: map[string][]agents.Outcome{"T1": {unreachable, finishedWith("T1", `{"status":"done","summary":"ok"}`)}}}
	run, _ := New(worker, []agents.Role{reader}, Policy{Retries: 1}, nil).Run(context.Background(), plan)
	if states(run) != "T1=succeeded" || run.Tasks[0].Attempts != 2 {
		t.Errorf("with a retry: %s after %d attempts", states(run), run.Tasks[0].Attempts)
	}

	worker = &fakeWorker{outcomes: map[string][]agents.Outcome{"T1": {unreachable, unreachable}}}
	run, _ = New(worker, []agents.Role{reader}, Policy{Retries: 1}, nil).Run(context.Background(), plan)
	if states(run) != "T1=failed" || run.Tasks[0].Attempts != 2 || !strings.Contains(run.Tasks[0].Reason, "Overloaded") {
		t.Errorf("retries used up: %s, %+v", states(run), run.Tasks[0])
	}
}

func TestRunTokenBudget(t *testing.T) {
	expensive := finishedWith("T1", `{"status":"done","summary":"ok"}`)
	expensive.Usage = llm.Usage{InputTokens: 900, OutputTokens: 100}
	worker := &fakeWorker{outcomes: map[string][]agents.Outcome{"T1": {expensive}}}
	policy := Policy{DefaultBudget: agents.Budget{MaxTokens: 5000}, MaxRunTokens: 1000}
	plan := ExecutionPlan{Tasks: []PlannedTask{{ID: "T1", Role: "writer", Goal: "a"}, {ID: "T2", Role: "writer", Goal: "b"}}}

	run, _ := New(worker, []agents.Role{writer}, policy, nil).Run(context.Background(), plan)
	if worker.tasks[0].Budget.MaxTokens != 1000 {
		t.Errorf("a task gets at most what the run has left: %+v", worker.tasks[0].Budget)
	}
	if states(run) != "T1=succeeded T2=skipped" || run.Tasks[1].Reason != "the run's token budget is used up (1000 of 1000)" {
		t.Errorf("got %s, %q", states(run), run.Tasks[1].Reason)
	}
}

func TestParallelOnlyForReadOnlyTasks(t *testing.T) {
	plan := ExecutionPlan{Tasks: []PlannedTask{{ID: "T1", Role: "reader", Goal: "a"}, {ID: "T2", Role: "reader", Goal: "b"}, {ID: "T3", Role: "reader", Goal: "c"}}}
	worker := &fakeWorker{delay: 50 * time.Millisecond}
	New(worker, []agents.Role{reader, writer}, Policy{MaxParallel: 2}, nil).Run(context.Background(), plan)
	if worker.most != 2 {
		t.Errorf("readers: at most %d at the same time, want 2", worker.most)
	}

	plan.Tasks[1].Role = "writer"
	worker = &fakeWorker{delay: 50 * time.Millisecond}
	run, _ := New(worker, []agents.Role{reader, writer}, Policy{MaxParallel: 2}, nil).Run(context.Background(), plan)
	if worker.most != 1 || run.Status != RunSucceeded {
		t.Errorf("a writer runs alone: at most %d at the same time, %s", worker.most, run.Status)
	}
	if order := worker.tasks[0].ID + worker.tasks[1].ID + worker.tasks[2].ID; order != "T1T2T3" {
		t.Errorf("the plan's order: %s", order)
	}
}

func TestCancel(t *testing.T) {
	plan := ExecutionPlan{Tasks: []PlannedTask{{ID: "T1", Role: "writer", Goal: "a"}, {ID: "T2", Role: "writer", Goal: "b"}}}
	ctx, cancel := context.WithCancel(context.Background())
	time.AfterFunc(50*time.Millisecond, cancel)
	run, _ := New(&fakeWorker{wait: true}, []agents.Role{writer}, Policy{}, nil).Run(ctx, plan)
	if run.Status != RunCancelled || states(run) != "T1=cancelled T2=cancelled" {
		t.Errorf("got %s %s", run.Status, states(run))
	}
}

// fakeContext prepares a context that names the role, the task text, and
// how many tasks had finished when it was built.
type fakeContext struct {
	worker *fakeWorker
}

func (f fakeContext) Prepare(ctx context.Context, role, task string) agents.PreparedContext {
	f.worker.mutex.Lock()
	finished := len(f.worker.tasks)
	f.worker.mutex.Unlock()
	return agents.PreparedContext{Text: fmt.Sprintf("prepared for %s after %d tasks: %s", role, finished, strings.ReplaceAll(task, "\n", " | ")), Tokens: 12}
}

func TestPreparedContext(t *testing.T) {
	worker := &fakeWorker{}
	plan := ExecutionPlan{Tasks: []PlannedTask{
		{ID: "T1", Role: "writer", Goal: "Change Order.", Context: "module order"},
		{ID: "T2", Role: "reader", Goal: "Check it.", DependsOn: []string{"T1"}},
	}}
	orchestrator := New(worker, []agents.Role{reader, writer}, Policy{}, nil)
	orchestrator.Context = fakeContext{worker: worker}
	if !orchestrator.PreparesContext() {
		t.Error("PreparesContext")
	}
	run, _ := orchestrator.Run(context.Background(), plan)

	// The manager's facts, then the prepared context, then the earlier results.
	if got := worker.task("T1").Context; got != "module order\n\nprepared for writer after 0 tasks: Change Order. | module order" {
		t.Errorf("T1's context:\n%s", got)
	}
	// T2's context is built when it starts, after T1 changed the repository,
	// and from T1's result too.
	if got := worker.task("T2").Context; !strings.HasPrefix(got, "prepared for reader after 1 tasks: Check it. | Results of the tasks this one builds on: | - T1 (writer):") ||
		!strings.Contains(got, "\n\nResults of the tasks this one builds on:\n- T1 (writer):") {
		t.Errorf("T2's context:\n%s", got)
	}
	if run.Tasks[0].Prepared == nil || run.Tasks[0].Prepared.Tokens != 12 || run.Tasks[1].Prepared == nil {
		t.Errorf("the run keeps the prepared contexts: %+v", run.Tasks)
	}
}

func TestTaskGetsFacts(t *testing.T) {
	worker := &fakeWorker{}
	facts := agents.Facts{Files: []agents.FileFact{{Path: "src/Order.java", Role: agents.FileEdit}}, TestsReaching: []string{"com.shop.OrderTest"}}
	expected := agents.ExpectedOutput{Tests: []string{"com.shop.OrderTest"}, ModularityTests: true}
	plan := ExecutionPlan{Tasks: []PlannedTask{{ID: "T1", Role: "writer", Goal: "Change Order.", Facts: facts, ExpectedOutput: expected}}}
	orchestrator := New(worker, []agents.Role{writer}, Policy{DefaultBudget: agents.Budget{MaxSteps: 3}}, nil)
	orchestrator.ArchitectureTests = []string{"ModularityTests"}
	if _, err := orchestrator.Run(context.Background(), plan); err != nil {
		t.Fatal(err)
	}
	task := worker.task("T1")
	if len(task.Facts.Files) != 1 || task.Facts.Files[0].Path != "src/Order.java" || task.Facts.TestsReaching[0] != "com.shop.OrderTest" {
		t.Errorf("facts: %+v", task.Facts)
	}
	if !task.ExpectedOutput.ModularityTests || task.ExpectedOutput.Tests[0] != "com.shop.OrderTest" || task.ArchitectureTests[0] != "ModularityTests" {
		t.Errorf("expected output: %+v, architecture tests %v", task.ExpectedOutput, task.ArchitectureTests)
	}
}
