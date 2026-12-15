package evaluation

import (
	"strings"
	"testing"

	"multi_agent/internal/benchmark"
	tt "multi_agent/internal/tools/testing"
)

// TestSuiteSkippedOnlyWhenAPropertyIsLost: the nine-minute suite is spared
// when the hidden tests already decided the run; an unknown, a timeout or a
// task without properties still get the suite.
func TestSuiteSkippedOnlyWhenAPropertyIsLost(t *testing.T) {
	task := &benchmark.Task{Properties: []string{"P1", "P3", "P4"}}
	modulith := "com.example.demo.BenchmarkZ1AModulithTests"
	ran := func(methods ...tt.MethodResult) testRuns {
		return testRuns{hidden: tt.Summary{Tests: len(methods), Methods: methods}, hiddenRan: true}
	}
	lost := ran(
		tt.MethodResult{Class: modulith, Method: "p1_noViolations", Status: "failed", Text: "violations"},
		tt.MethodResult{Class: modulith, Method: "p3_noWorkarounds", Status: "passed"})
	reason := Evaluator{Task: task}.suiteSkipReason(&Quality{HiddenTests: []string{"BenchmarkZ1AModulithTests"}}, lost)
	if !strings.Contains(reason, "lost P1") {
		t.Errorf("a lost property skips the suite: %q", reason)
	}

	for name, runs := range map[string]testRuns{
		"all pass":            ran(tt.MethodResult{Class: modulith, Method: "p1_noViolations", Status: "passed"}),
		"an error is unknown": ran(tt.MethodResult{Class: modulith, Method: "p1_noViolations", Status: "error", Text: "boom"}),
		"a timeout":           ran(tt.MethodResult{Class: "com.example.demo.BenchmarkZ1ABehaviorTests", Method: "p4_figuresReachTheCard", Status: "failed", Text: "ConditionTimeoutException"}),
		"hidden did not run":  {hidden: tt.Summary{}, hiddenRan: false},
	} {
		if reason := (Evaluator{Task: task}).suiteSkipReason(&Quality{}, runs); reason != "" {
			t.Errorf("%s: the suite must run, got %q", name, reason)
		}
	}
	if reason := (Evaluator{}).suiteSkipReason(&Quality{}, lost); reason != "" {
		t.Errorf("without a task with properties the suite always runs: %q", reason)
	}
}
