package manager

import (
	"context"
	"encoding/json"
	"os"
	"path/filepath"
	"strings"
	"testing"

	"multi_agent/internal/agents"
	"multi_agent/internal/llm"
	"multi_agent/internal/orchestration"
)

const asks = `{"interpretation":"unclear","modules":[],"tasks":[],"unresolved_questions":["Which desk?","Keep the old one?"]}`

// askedAfter is a planning that ended with questions after some
// exploration: the conversation has the exploration in it.
func askedAfter(steps int) agents.Outcome {
	outcome := planned(asks)
	outcome.Steps = steps
	outcome.Messages = []llm.Message{
		{Role: llm.RoleUser, Text: "User task: fix the desk"},
		{Role: llm.RoleAssistant, ToolCalls: []llm.ToolCall{{ID: "1", Name: "read_file"}}},
		{Role: llm.RoleUser, ToolResults: []llm.ToolResult{{CallID: "1", Content: "class Desk {}"}}},
		{Role: llm.RoleAssistant, ToolCalls: []llm.ToolCall{{ID: "2", Name: "finish"}}},
		{Role: llm.RoleUser, ToolResults: []llm.ToolResult{{CallID: "2", Content: "result accepted"}}},
	}
	return outcome
}

func TestQuestionsGetTheArbitersAnswer(t *testing.T) {
	runner := &fakeRunner{outcomes: []agents.Outcome{askedAfter(4), planned(twoTasks)}}
	executor := &fakeExecutor{roles: workerRoles, runs: []orchestration.Run{runWith(orchestration.RunSucceeded, coderDone, testsPassed)}}
	report := New(runner, executor, DefaultConfig).Handle(context.Background(), UserTask{Description: "Fix the desk."})

	if report.Status != StatusDone || !report.Arbitrated || report.Arbitration == nil || len(executor.plans) != 1 {
		t.Fatalf("got %s %q, arbitrated %v, %d plans ran", report.Status, report.Problem, report.Arbitrated, len(executor.plans))
	}
	arbiter := runner.tasks[1]
	if arbiter.ID != "plan-arbiter" || len(arbiter.Continue) != 5 || arbiter.Continue[2].ToolResults[0].Content != "class Desk {}" {
		t.Errorf("the arbiter task continues the planning: %s, %d messages", arbiter.ID, len(arbiter.Continue))
	}
	// The finish call that handed in the questions is answered with
	// "questions received", not "result accepted"; the planning's own
	// conversation is not changed.
	if got := arbiter.Continue[4].ToolResults[0].Content; got != "questions received; the answers follow" {
		t.Errorf("the answer to the questions' finish call: %q", got)
	}
	if runner.outcomesSent(0).Messages[4].ToolResults[0].Content != "result accepted" {
		t.Error("the first planning's messages must stay as they were")
	}
	for _, want := range []string{"You asked:\n- Which desk?\n- Keep the old one?\n", decisionRule, "plan now."} {
		if !strings.Contains(arbiter.Goal, want) {
			t.Errorf("the arbiter's message misses %q:\n%s", want, arbiter.Goal)
		}
	}
	if len(report.Questions) != 1 || report.Questions[0].Round != 1 || len(report.Questions[0].Questions) != 2 {
		t.Errorf("questions: %+v", report.Questions)
	}
	// The planning rows stay one per plan; the arbitration's tokens count.
	if len(report.Planning) != 1 || report.Usage.InputTokens != 1000+1000+5000 {
		t.Errorf("%d plannings, usage %+v", len(report.Planning), report.Usage)
	}
}

func TestQuestionsTwiceEscalate(t *testing.T) {
	runner := &fakeRunner{outcomes: []agents.Outcome{askedAfter(4), planned(asks)}}
	executor := &fakeExecutor{roles: workerRoles}
	report := New(runner, executor, DefaultConfig).Handle(context.Background(), UserTask{Description: "Fix the desk."})
	if report.Status != StatusEscalated || len(executor.plans) != 0 || len(report.Questions) != 2 || report.Questions[1].Round != 2 {
		t.Errorf("got %s, %d plans ran, questions %+v", report.Status, len(executor.plans), report.Questions)
	}
	if report.Problem != "the manager asked again after the arbiter's answer" {
		t.Errorf("problem: %q", report.Problem)
	}
}

func TestQuestionsInRepairFail(t *testing.T) {
	runner := &fakeRunner{outcomes: []agents.Outcome{planned(twoTasks), planned(asks)}}
	executor := &fakeExecutor{roles: workerRoles, runs: []orchestration.Run{runWith(orchestration.RunSucceeded, coderDone, testsFailed)}}
	report := New(runner, executor, DefaultConfig).Handle(context.Background(), UserTask{Description: "Add DESK."})
	if report.Status != StatusFailed || report.Arbitrated || len(runner.tasks) != 2 ||
		!strings.HasPrefix(report.Problem, "the manager could not plan a repair: Which desk?") {
		t.Errorf("got %s %q, arbitrated %v", report.Status, report.Problem, report.Arbitrated)
	}
}

func TestPlanWithQuestionsRuns(t *testing.T) {
	var plan map[string]any
	json.Unmarshal([]byte(twoTasks), &plan)
	plan["unresolved_questions"] = []string{"Should DESK be public?"}
	withQuestions, _ := json.Marshal(plan)
	runner := &fakeRunner{outcomes: []agents.Outcome{planned(string(withQuestions))}}
	executor := &fakeExecutor{roles: workerRoles, runs: []orchestration.Run{runWith(orchestration.RunSucceeded, coderDone, testsPassed)}}
	report := New(runner, executor, DefaultConfig).Handle(context.Background(), UserTask{Description: "Add DESK."})
	if report.Status != StatusDone || report.Arbitrated || len(report.OpenQuestions) != 1 || len(report.Questions) != 0 {
		t.Errorf("got %s, arbitrated %v, open %v, questions %v", report.Status, report.Arbitrated, report.OpenQuestions, report.Questions)
	}
}

func TestArbiterGetsAnAllowance(t *testing.T) {
	first := askedAfter(20) // of 25 steps; 1 000 input + 100 output tokens
	runner := &fakeRunner{outcomes: []agents.Outcome{first, planned(asks)}}
	New(runner, &fakeExecutor{roles: workerRoles}, DefaultConfig).Handle(context.Background(), UserTask{Description: "x"})
	budget := runner.tasks[1].Budget
	if budget.MaxSteps != 5+5 || budget.MaxTokens != 100_000-first.Usage.Counted()+20_000 {
		t.Errorf("budget: %+v", budget)
	}
	if !strings.HasSuffix(runner.tasks[1].Goal, "Budget: at most 10 more model calls.") {
		t.Errorf("the message ends with the budget: %q", runner.tasks[1].Goal)
	}
}

func TestPolicyIsInTheInstructions(t *testing.T) {
	if !strings.Contains(instructions, decisionPolicy) || !strings.Contains(decisionPolicy, decisionRule) {
		t.Error("the instructions carry the policy, and the policy the rule, word for word")
	}
	// The manager's instructions are the same in every mode; only its tools differ.
	for _, mode := range []Mode{ModeBaseline, ModeManagerIntelligence, ModeRepositoryIntelligence} {
		config := DefaultConfig
		config.Mode = mode
		if role := New(nil, &fakeExecutor{roles: workerRoles}, config).role(); role.Instructions != instructions {
			t.Errorf("mode %s has other instructions", mode)
		}
	}
}

// TestArbiterIsNeutral: apart from the questions and the budget, the
// arbiter's message is a fixed frame around the rule, so it carries no
// design information the manager of the other condition lacks.
func TestArbiterIsNeutral(t *testing.T) {
	message := arbiterMessage([]string{"Q1?"}, agents.Budget{MaxSteps: 7})
	frame := "You asked:\n- Q1?\nThere is no one to ask. Apply the rule you were given: " + decisionRule +
		". Decide, write your decisions down as assumptions, and plan now.\nBudget: at most 7 more model calls."
	if message != frame {
		t.Errorf("got:\n%s\nwant:\n%s", message, frame)
	}
}

func TestRuleSaysDoTheTask(t *testing.T) {
	if !strings.HasPrefix(decisionRule, "do the task as stated") {
		t.Error("the rule must keep 'do the task as stated': without it, 'change the least' allows changing nothing")
	}
}

// TestArbiterRendersRecordedQuestions uses the first six questions the RI
// managers asked on M1, copied word for word from the runs.log of
// results-nt-ticket-5x and results-nt-ticket-M1-3modes (2026-10-10).
func TestArbiterRendersRecordedQuestions(t *testing.T) {
	content, err := os.ReadFile(filepath.Join("testdata", "recorded-questions.txt"))
	if err != nil {
		t.Fatal(err)
	}
	recorded := strings.Split(strings.TrimSpace(strings.ReplaceAll(string(content), "\r\n", "\n")), "\n")
	if len(recorded) != 6 {
		t.Fatalf("%d recorded questions, want 6", len(recorded))
	}
	message := arbiterMessage(recorded, agents.Budget{MaxSteps: 5})
	for _, question := range recorded {
		if !strings.Contains(message, "\n- "+question+"\n") {
			t.Errorf("missing %q", question)
		}
	}
}

// outcomesSent is the outcome the fake runner handed out for its i-th task.
func (f *fakeRunner) outcomesSent(i int) agents.Outcome {
	return f.outcomes[i]
}
