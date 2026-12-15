package evaluation

import (
	"context"
	"fmt"
	"strings"

	"multi_agent/internal/benchmark"
	"multi_agent/internal/tools/testing"
)

// testRuns is what the test runs after a task left: the separate run of the
// hidden tests, the suite (or only the architecture tests), and the report
// lines each run wrote.
type testRuns struct {
	suite        testing.Summary
	hidden       testing.Summary
	suiteReport  []benchmark.ReportLine
	hiddenReport []benchmark.ReportLine
	hiddenRan    bool // the separate run of the hidden tests reported tests
}

// runTests runs the hidden tests and then the suite, and fills the counts
// of quality; problems collects what could not be checked. The hidden tests
// go first: for a task with properties, a lost property decides the verdict
// whatever the suite says, so the suite (nine minutes on notjusttours) is
// skipped then and Quality.SuiteSkipped says why.
func (e Evaluator) runTests(ctx context.Context, quality *Quality, problems *[]string) testRuns {
	var runs testRuns

	if len(quality.HiddenTests) > 0 {
		// Hidden tests that do not compile (e.g. a class named differently than
		// the task said) fail the task.
		e.removeReport(problems)
		runs.hidden = testing.Run(ctx, e.Workspace, quality.HiddenTests, e.TestTimeout)
		runs.hiddenReport = e.readReport(problems)
		runs.hiddenRan = runs.hidden.Tests > 0
		quality.HiddenTestsRun, quality.HiddenTestsFailed = runs.hidden.Tests, runs.hidden.Failed+runs.hidden.Errors
		if runs.hidden.CompilerErrors > 0 && runs.hidden.Tests == 0 {
			quality.HiddenTestsFailed = len(quality.HiddenTests)
		}
		if runs.hidden.Problem != "" && runs.hidden.Tests > 0 {
			*problems = append(*problems, "hidden tests: "+runs.hidden.Problem)
		}
	}

	if reason := e.suiteSkipReason(quality, runs); reason != "" {
		quality.SuiteSkipped = reason
		return runs
	}

	e.removeReport(problems)
	switch {
	case !e.SkipFullSuite:
		runs.suite = testing.Run(ctx, e.Workspace, nil, e.TestTimeout)
		quality.FullSuite = true
	case len(e.ArchitectureTests) > 0:
		runs.suite = testing.Run(ctx, e.Workspace, e.ArchitectureTests, e.TestTimeout)
	}
	runs.suiteReport = e.readReport(problems)
	tests := runs.suite
	quality.TestsRun, quality.TestsPassed, quality.TestsFailed = tests.Tests, tests.Passed, tests.Failed
	quality.TestErrors, quality.TestsSkipped = tests.Errors, tests.Skipped
	for _, name := range e.ArchitectureTests {
		class := tests.Class(name)
		quality.ArchitectureTestsRun += class.Tests
		quality.ArchitectureTestsFailed += class.Failed
	}
	if tests.Problem != "" {
		*problems = append(*problems, "tests: "+tests.Problem)
	}

	if len(quality.HiddenTests) > 0 && runs.hidden.Tests == 0 && runs.hidden.CompilerErrors == 0 {
		// The separate run itself failed (on 2026-10-10 a test JVM did not start
		// for lack of memory): the hidden classes also ran in the whole suite,
		// so their results come from there.
		for _, name := range quality.HiddenTests {
			class := tests.Class(name)
			quality.HiddenTestsRun += class.Tests
			quality.HiddenTestsFailed += class.Failed
		}
		reason := runs.hidden.Problem
		if reason == "" {
			reason = fmt.Sprintf("exit code %d", runs.hidden.ExitCode)
		}
		*problems = append(*problems, "hidden tests: the separate run reported no test ("+reason+"); counted from the whole suite instead")
	}
	return runs
}

// suiteSkipReason says why the suite need not run: for a task with
// properties, the hidden tests already lost one, and a lost property makes
// the run not solved whatever the suite says. "" when the suite must run:
// no task with properties, the hidden tests did not run, or nothing is lost
// yet (an unknown or a timeout still needs the suite's evidence).
func (e Evaluator) suiteSkipReason(quality *Quality, runs testRuns) string {
	if e.Task == nil || len(e.Task.Properties) == 0 || !runs.hiddenRan {
		return ""
	}
	verdicts := classify(runs.hidden.Methods, runs.hiddenReport, e.Task.Flaky, true, basePackageOf(runs.hidden.Methods))
	var lost []string
	for _, property := range []string{"P1", "P2", "P3", "P4", "P5", "P6"} {
		if properties(verdicts, e.Task.Properties)[property] == VerdictLost {
			lost = append(lost, property)
		}
	}
	if len(lost) == 0 {
		return ""
	}
	return "the hidden tests lost " + strings.Join(lost, ", ") + ": the run is not solved whatever the suite says"
}

// removeReport empties the report file before a test run.
func (e Evaluator) removeReport(problems *[]string) {
	if err := benchmark.RemoveReport(e.Workspace.Root()); err != nil {
		*problems = append(*problems, "report file: "+err.Error())
	}
}

// readReport reads what a test run wrote into the report file.
func (e Evaluator) readReport(problems *[]string) []benchmark.ReportLine {
	lines, err := benchmark.ReadReport(e.Workspace.Root())
	if err != nil {
		*problems = append(*problems, "report file: "+err.Error())
	}
	return lines
}
