package orchestration

import (
	"context"
	"strings"
	"testing"

	"multi_agent/internal/agents"
)

func TestCheckTeam(t *testing.T) {
	coder := func(id string) PlannedTask { return PlannedTask{ID: id, Role: agents.Coder.Name, Goal: "change"} }
	tester := func(id string, after ...string) PlannedTask {
		return PlannedTask{ID: id, Role: agents.Tester.Name, Goal: "check", DependsOn: after}
	}
	tests := []struct {
		name  string
		tasks []PlannedTask
		want  string
	}{
		{"the standard plan", []PlannedTask{coder("T1"), tester("T2", "T1")}, ""},
		{"two coders (P2 pilot, M1 and M3 runs)", []PlannedTask{coder("T1"), coder("T2"), tester("T3", "T1", "T2")}, "you planned 2 coder tasks"},
		{"no tester", []PlannedTask{coder("T1")}, "you planned no tester task"},
		{"no coder", []PlannedTask{tester("T1")}, "you planned no coder task"},
		{"tester not after the coder", []PlannedTask{coder("T1"), tester("T2")}, "the tester task T2 does not depend on the coder task T1"},
	}
	for _, test := range tests {
		err := ExecutionPlan{Tasks: test.tasks}.CheckTeam(DefaultPolicy.Team())
		switch {
		case test.want == "" && err != nil:
			t.Errorf("%s: %v", test.name, err)
		case test.want != "" && (err == nil || !strings.Contains(err.Error(), test.want)):
			t.Errorf("%s: want %q, got %v", test.name, test.want, err)
		case err != nil && !strings.HasPrefix(err.Error(), "plan one coder task and one tester task that depends on it; "):
			t.Errorf("%s: the message says what to change: %v", test.name, err)
		}
	}
}

func TestCheckTeamOnRepairPlan(t *testing.T) {
	// A repair plan that only runs the tests again is refused like a first plan.
	repair := ExecutionPlan{Summary: "run them again", Tasks: []PlannedTask{{ID: "R1", Role: agents.Tester.Name, Goal: "run again"}}}
	if err := repair.CheckTeam(DefaultPolicy.Team()); err == nil || !strings.Contains(err.Error(), "you planned no coder task") {
		t.Errorf("got %v", err)
	}
}

// The team's roles, with the real names; the tester here changes nothing.
var (
	coderRole  = agents.Coder
	testerRole = agents.Role{Name: agents.Tester.Name}
)

func TestFixedTeamIsEnforced(t *testing.T) {
	worker := &fakeWorker{}
	policy := Policy{DefaultBudget: agents.Budget{MaxSteps: 3}, FixedTeam: true}
	plan := ExecutionPlan{Tasks: []PlannedTask{
		{ID: "T1", Role: coderRole.Name, Goal: "a"}, {ID: "T2", Role: coderRole.Name, Goal: "b"}, {ID: "T3", Role: testerRole.Name, Goal: "c", DependsOn: []string{"T1", "T2"}},
	}}
	_, err := New(worker, []agents.Role{coderRole, testerRole}, policy, nil).Run(context.Background(), plan)
	if err == nil || !strings.Contains(err.Error(), "you planned 2 coder tasks") || len(worker.tasks) != 0 {
		t.Errorf("err %v, %d tasks ran", err, len(worker.tasks))
	}
	if !DefaultPolicy.FixedTeam {
		t.Error("every real run has guard G1")
	}
}

// TestFailedTaskIsRetriedOnce makes guard G9 explicit: a task whose model
// could not be reached is started once more, and not a third time.
func TestFailedTaskIsRetriedOnce(t *testing.T) {
	failed := agents.Outcome{TaskID: "T1", Status: agents.StatusFailed, Error: "connection reset"}
	worker := &fakeWorker{outcomes: map[string][]agents.Outcome{"T1": {failed, failed, failed}}}
	plan := ExecutionPlan{Tasks: []PlannedTask{{ID: "T1", Role: coderRole.Name, Goal: "a"}}}
	run, _ := New(worker, []agents.Role{coderRole}, Policy{DefaultBudget: agents.Budget{MaxSteps: 3}, Retries: 1}, nil).Run(context.Background(), plan)
	if worker.attempts["T1"] != 2 || run.Tasks[0].State != TaskFailed || run.Tasks[0].Attempts != 2 {
		t.Errorf("attempts %d, state %s", worker.attempts["T1"], run.Tasks[0].State)
	}
}
