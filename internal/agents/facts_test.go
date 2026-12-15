package agents

import (
	"context"
	"strings"
	"testing"

	"multi_agent/internal/llm"
)

func TestFirstMessageListsFacts(t *testing.T) {
	task := Task{
		Role: Coder,
		Goal: "Move the locale sync endpoint to customer.",
		Facts: Facts{
			Files: []FileFact{
				{Path: "src/main/java/a/security/LocaleSyncController.java", Role: FileMove, To: "src/main/java/a/customer/LocaleSyncController.java"},
				{Path: "src/main/java/a/security/SessionResponseAssembler.java", Role: FileEdit},
			},
			Callers:       []string{"a.security.SessionResponseAssembler -> a.customer.CustomerQueries"},
			TestsReaching: []string{"a.security.LocaleSyncEndpointTest"},
		},
		ExpectedOutput:    ExpectedOutput{Tests: []string{"a.customer.LocaleSyncEndpointTest"}, ModularityTests: true},
		ArchitectureTests: []string{"ModularityTests"},
	}
	want := "Task: Move the locale sync endpoint to customer.\n\n" +
		"Files of this task (from the plan; start with these):\n" +
		"- move    src/main/java/a/security/LocaleSyncController.java -> src/main/java/a/customer/LocaleSyncController.java\n" +
		"- edit    src/main/java/a/security/SessionResponseAssembler.java\n" +
		"Callers: a.security.SessionResponseAssembler -> a.customer.CustomerQueries\n" +
		"Tests that reach this code: a.security.LocaleSyncEndpointTest\n" +
		"If the build or a test shows a file the list is missing, find it with search and name it in your report.\n" +
		"When you are done, these tests must pass: a.customer.LocaleSyncEndpointTest, and ModularityTests.\n" +
		"\nBudget: at most 10 model calls. Hand in your result with the finish tool."
	if got := firstMessage(task, 10); got != want {
		t.Errorf("got:\n%s\nwant:\n%s", got, want)
	}
}

func TestFirstMessageForTester(t *testing.T) {
	task := Task{Role: Tester, Goal: "Run the tests.",
		ExpectedOutput: ExpectedOutput{Tests: []string{"a.customer.LocaleSyncEndpointTest", "a.customer.RegistrationTest"}, ModularityTests: true}}
	got := firstMessage(task, 10)
	if !strings.Contains(got, "Run exactly these test classes plus the project's architecture tests: a.customer.LocaleSyncEndpointTest, a.customer.RegistrationTest\n") {
		t.Errorf("got:\n%s", got)
	}
	if strings.Contains(got, "Files of this task") || strings.Contains(got, "If the build") {
		t.Errorf("a tester task without files lists none:\n%s", got)
	}
}

func TestFirstMessageWithoutFactsIsUnchanged(t *testing.T) {
	got := firstMessage(Task{Role: reader, Goal: "Find the order."}, 5)
	if got != "Task: Find the order.\n\nBudget: at most 5 model calls. Hand in your result with the finish tool." {
		t.Errorf("got %q", got)
	}
}

func TestRefusedFinishIsCounted(t *testing.T) {
	model := &scriptedLLM{responses: []llm.Response{
		calls(call("1", "finish", `{"status":"maybe","summary":"x"}`)),
		calls(call("2", "finish", `{"status":"done","summary":"x"}`)),
	}}
	outcome := newRuntime(model).Run(context.Background(), Task{ID: "T1", Role: reader, Goal: "x", Budget: Budget{MaxSteps: 5}})
	if outcome.Status != StatusFinished || outcome.FinishRefusals != 1 {
		t.Errorf("got %s with %d refusals", outcome.Status, outcome.FinishRefusals)
	}
}
