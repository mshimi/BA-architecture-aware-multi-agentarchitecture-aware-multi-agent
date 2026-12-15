package evaluation

import (
	"context"
	"encoding/json"
	"path/filepath"
	"strings"

	"multi_agent/internal/benchmark"
	"multi_agent/internal/tools/testing"
)

// judge fills the verdict fields of a benchmark task with properties: the
// verdict of every test method, the properties, the timeout route, the
// reports the hidden tests wrote, the diagnostic, and whether the
// evaluation ran through at all. Solved itself is decided by Verdict, which
// needs the team's status too.
func (e Evaluator) judge(ctx context.Context, quality *Quality, runs testRuns) {
	task := e.Task
	hiddenSet := map[string]bool{}
	for _, class := range quality.HiddenTests {
		hiddenSet[class] = true
	}

	// The hidden methods come from their separate run; when that run
	// reported nothing, from the suite, which ran them too.
	hiddenMethods, stages := runs.hidden.Methods, runs.hiddenReport
	if !runs.hiddenRan {
		hiddenMethods, stages = ofClasses(runs.suite.Methods, hiddenSet, true), runs.suiteReport
	}
	suiteMethods := ofClasses(runs.suite.Methods, hiddenSet, false)
	base := basePackageOf(append(append([]testing.MethodResult{}, runs.suite.Methods...), hiddenMethods...))

	hiddenVerdicts := classify(hiddenMethods, stages, task.Flaky, true, base)
	suiteVerdicts := classify(suiteMethods, nil, task.Flaky, false, base)
	var undecidable []string
	var rerunHidden, rerunSuite *Rerun
	var reason string
	hiddenVerdicts, rerunHidden, reason = e.settleTimeouts(ctx, hiddenVerdicts, task.Flaky, true, base)
	undecidable = appendReason(undecidable, reason)
	suiteVerdicts, rerunSuite, reason = e.settleTimeouts(ctx, suiteVerdicts, task.Flaky, false, base)
	undecidable = appendReason(undecidable, reason)
	quality.Rerun = mergeReruns(rerunHidden, rerunSuite)

	quality.Properties = properties(hiddenVerdicts, task.Properties)
	for _, verdict := range hiddenVerdicts {
		if verdict.Verdict != VerdictPass {
			quality.Methods = append(quality.Methods, verdict)
		}
	}
	for _, verdict := range suiteVerdicts {
		switch verdict.Verdict {
		case VerdictLost:
			quality.SuiteLost++
		case VerdictUnknown:
			quality.SuiteUnknown++
		}
		if verdict.Verdict != VerdictPass {
			quality.Methods = append(quality.Methods, verdict)
		}
	}

	quality.Reports = map[string]json.RawMessage{}
	for _, line := range stages {
		if line.Kind == "report" && line.Name != "" {
			quality.Reports[line.Name] = line.Data
		}
	}

	switch {
	case runs.suite.Problem != "":
		undecidable = appendReason(undecidable, "the suite did not run: "+runs.suite.Problem)
	case runs.hidden.CompilerErrors > 0 && runs.hidden.Tests == 0:
		undecidable = appendReason(undecidable, "the hidden tests do not compile")
	case len(hiddenMethods) == 0:
		undecidable = appendReason(undecidable, "no hidden test ran")
	}
	quality.Undecidable = strings.Join(undecidable, "; ")

	e.diagnose(ctx, quality)
}

// ofClasses keeps the methods of the classes in the set (in true) or of
// the others (in false); the set holds simple class names.
func ofClasses(methods []testing.MethodResult, set map[string]bool, in bool) []testing.MethodResult {
	var kept []testing.MethodResult
	for _, method := range methods {
		if set[simpleName(method.Class)] == in {
			kept = append(kept, method)
		}
	}
	return kept
}

func appendReason(reasons []string, reason string) []string {
	if reason == "" {
		return reasons
	}
	return append(reasons, reason)
}

// mergeReruns joins the second runs of the hidden and the suite methods
// into one record; nil when neither ran.
func mergeReruns(a, b *Rerun) *Rerun {
	if a == nil {
		return b
	}
	if b == nil {
		return a
	}
	return &Rerun{Classes: append(a.Classes, b.Classes...), Methods: append(a.Methods, b.Methods...)}
}

// diagnose runs the task's diagnostic test alone and keeps what it
// observed as R2; the diagnostic never fails a run, and a diagnostic that
// could not run (its sliced context did not start) leaves its error as the
// observation.
func (e Evaluator) diagnose(ctx context.Context, quality *Quality) {
	task := e.Task
	if task.Diagnostic == "" || task.DiagnosticTest == "" {
		return
	}
	root := e.Workspace.Root()
	if _, err := benchmark.CopyTests(filepath.Join(task.Folder, task.Diagnostic), root); err != nil {
		quality.Reports["R2"] = errorObservation("the diagnostic could not be copied: " + err.Error())
		return
	}
	benchmark.RemoveReport(root)
	result := testing.Run(ctx, e.Workspace, []string{task.DiagnosticTest}, e.TestTimeout)
	lines, _ := benchmark.ReadReport(root)
	for _, line := range lines {
		if line.Kind == "report" && line.Name != "" {
			quality.Reports[line.Name] = line.Data
		}
	}
	if _, reported := quality.Reports["R2"]; reported {
		return
	}
	text := result.Problem
	for _, method := range result.Methods {
		if text == "" && method.Status != "passed" {
			text = method.Text
		}
	}
	if text == "" {
		text = "the diagnostic reported nothing"
	}
	quality.Reports["R2"] = errorObservation(text)
}

// errorObservation is the R2 line of a diagnostic that did not observe:
// the context did not start, with the error as the evidence.
func errorObservation(text string) json.RawMessage {
	data, _ := json.Marshal(map[string]any{"context_started": false, "error": text})
	return data
}
