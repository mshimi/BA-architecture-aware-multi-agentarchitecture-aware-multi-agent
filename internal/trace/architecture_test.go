package trace

import (
	"encoding/json"
	"strings"
	"testing"
	"time"
)

// roundTrip writes events and reads them back, so Data is what Read gives.
func roundTrip(t *testing.T, events []Event) []Event {
	t.Helper()
	recorder, err := New(t.TempDir())
	if err != nil {
		t.Fatal(err)
	}
	for _, event := range events {
		recorder.Record(event)
	}
	read, err := Read(recorder.Folder())
	if err != nil {
		t.Fatal(err)
	}
	return read
}

func TestArchitectureMarkdownGate(t *testing.T) {
	at := time.Date(2026, 10, 10, 0, 41, 12, 0, time.UTC)
	events := roundTrip(t, []Event{
		{Kind: KindRunStarted, Data: RunStarted{ViolationsBefore: []string{}, ArchitectureTests: []string{"ModularityTests"}}},
		{Kind: KindTaskStarted, Task: "T1", Role: "coder"},
		{Kind: KindArchitectureCheck, Time: at, Task: "T1", Role: "coder", Step: 6, Seconds: 0.9, Tool: "apply_patch",
			Data: CheckData{Kind: "gate", Violations: []string{"cycle: customer: a cycle"}, Introduced: []string{"cycle: customer: a cycle"}}},
		{Kind: KindArchitectureCheck, Time: at.Add(28 * time.Second), Task: "T1", Role: "coder", Step: 8, Seconds: 0.9, Tool: "apply_patch",
			Data: CheckData{Kind: "gate"}},
		{Kind: KindArchitectureCheck, Task: "T2", Role: "tester", Step: 3, Seconds: 14.2, Tool: "run_tests", Data: CheckData{Kind: "tests", Tests: 3}},
		{Kind: KindEvaluation, Data: Evaluation{ArchitectureChecked: true, ViolationsAfter: 0, ArchitectureTestsRun: 3}},
		{Kind: KindRunEnded, Data: RunEnded{Success: true, Architecture: GateComparison{GateCompared: true}}},
	})
	table := ArchitectureMarkdown(events)
	for _, want := range []string{
		"| before the task | harness | – | violations (RI) | – | – | 0 violations |",
		"| 00:41:12 | T1 coder | 6 | gate | apply_patch | 0.9 s | 0 existed, 1 introduced: cycle: customer: a cycle |",
		"| 00:41:40 | T1 coder | 8 | gate | apply_patch | 0.9 s | 0 existed, 0 introduced; removed: cycle: customer: a cycle (survived 2 steps) |",
		"| T2 tester | 3 | run_tests ModularityTests | asked | 14.2 s | 3 tests, 0 failed |",
		"| evaluation | harness | – | violations (RI), architecture tests | – | – | 0 violations (RI), 0 new; architecture tests: 3 run, 0 failed |",
		"| verdict | | | | | | no new violation at the end; 1 introduced during the run, 1 removed; architecture tests green; gate agreed |",
	} {
		if !strings.Contains(table, want) {
			t.Errorf("missing %q in:\n%s", want, table)
		}
	}
}

func TestArchitectureMarkdownRemovedInALaterTask(t *testing.T) {
	events := roundTrip(t, []Event{
		{Kind: KindArchitectureCheck, Task: "T1", Step: 4, Tool: "apply_patch", Data: CheckData{Kind: "gate", Introduced: []string{"x"}}},
		{Kind: KindArchitectureCheck, Task: "R1", Step: 2, Tool: "ri_violations", Data: CheckData{Kind: "query"}},
	})
	if table := ArchitectureMarkdown(events); !strings.Contains(table, "removed: x (removed in R1)") {
		t.Errorf("got:\n%s", table)
	}
}

func TestArchitectureMarkdownOldTrace(t *testing.T) {
	events := roundTrip(t, []Event{
		{Kind: KindRunStarted, Data: map[string]any{"mode": "baseline"}},
		{Kind: KindTaskStarted, Task: "T2", Role: "tester"},
		{Kind: KindToolCall, Task: "T2", Step: 3, Seconds: 31.5, Tool: "run_tests",
			Arguments: json.RawMessage(`{"tests":["com.example.demo.ModularityTests","LocaleSyncEndpointTest"]}`),
			Result:    "7 tests (maven): 7 passed, 0 failed, 0 errors, 0 skipped\nmore"},
		{Kind: KindToolCall, Task: "T1", Step: 5, Tool: "run_tests", Arguments: json.RawMessage(`{"tests":["OrderTest"]}`), Result: "1 tests"},
	})
	table := ArchitectureMarkdown(events)
	if !strings.Contains(table, "| before the task | harness | – | violations (RI) | – | – | – |") ||
		!strings.Contains(table, "| T2 tester | 3 | run_tests | – | 31.5 s | 7 tests (maven): 7 passed, 0 failed, 0 errors, 0 skipped |") ||
		strings.Contains(table, "OrderTest") || !strings.Contains(table, "| verdict | | | | | | not evaluated |") {
		t.Errorf("got:\n%s", table)
	}
}
