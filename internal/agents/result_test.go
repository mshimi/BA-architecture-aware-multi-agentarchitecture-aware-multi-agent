package agents

import (
	"encoding/json"
	"slices"
	"testing"

	"multi_agent/internal/llm"
)

func TestResultFields(t *testing.T) {
	report := json.RawMessage(`{"status":"failed","summary":"one test failed","tests_run":["OrderTest"],"failures":["OrderTest#places: expected 2 but was 3"]}`)
	if ResultStatus(report) != ResultFailed || ResultSummary(report) != "one test failed" ||
		!slices.Equal(ResultFailures(report), []string{"OrderTest#places: expected 2 but was 3"}) {
		t.Errorf("status %q, summary %q, failures %v", ResultStatus(report), ResultSummary(report), ResultFailures(report))
	}
	blocked := Outcome{Result: json.RawMessage(`{"status":"blocked","summary":"the build is broken"}`)}
	if !blocked.Blocked() || (Outcome{Result: json.RawMessage(`{"status":"done"}`)}).Blocked() {
		t.Error("Blocked reads the status")
	}
	if ResultStatus(nil) != "" || ResultStatus(json.RawMessage(`not json`)) != "" || ResultFailures(json.RawMessage(`{}`)) != nil {
		t.Error("a missing or invalid result has no fields")
	}
	// The roles' schemas accept exactly these statuses.
	if ResultDone != "done" || ResultBlocked != "blocked" || ResultPassed != "passed" || ResultFailed != "failed" {
		t.Error("the status constants are the words of the schemas")
	}
}

func TestResultAnswered(t *testing.T) {
	earlier := []llm.Message{
		{Role: llm.RoleUser, Text: "Task: plan"},
		{Role: llm.RoleAssistant, ToolCalls: []llm.ToolCall{call("2", "finish", `{"status":"done","summary":"questions"}`)}},
		{Role: llm.RoleUser, ToolResults: []llm.ToolResult{{CallID: "2", Content: resultAccepted}}},
	}
	answered := ResultAnswered(earlier, "Your questions were answered; the answers follow.")
	if len(answered) != 3 || answered[2].ToolResults[0].Content != "Your questions were answered; the answers follow." {
		t.Errorf("got %+v", answered)
	}
	if earlier[2].ToolResults[0].Content != resultAccepted {
		t.Error("the earlier conversation must not be changed")
	}
	if got := ResultAnswered(nil, "x"); len(got) != 0 {
		t.Errorf("no conversation: %+v", got)
	}
}
