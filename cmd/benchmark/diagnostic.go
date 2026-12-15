package main

import (
	"context"
	"fmt"
	"path/filepath"
	"strings"
	"time"

	"multi_agent/internal/benchmark"
	"multi_agent/internal/tools"
	"multi_agent/internal/tools/testing"
)

// checkDiagnostic applies each diagnostic patch (a repair the hidden tests
// accept, e.g. one that reads another module's tables) to a new copy of
// the project, runs the hidden tests, which must pass, and the task's
// diagnostic test alone, and compares its observation with what the task
// expects (diagnostic_expected). It returns a cell for the table.
func checkDiagnostic(ctx context.Context, project benchmark.Project, task benchmark.Task, source, dest string) (string, bool) {
	patches, err := benchmark.DiagnosticPatches(task)
	if err != nil {
		return oneLine(err.Error()), false
	}
	if len(patches) == 0 {
		return "–", true
	}
	fits := 0
	var details []string
	for _, patch := range patches {
		name := strings.TrimSuffix(filepath.Base(patch), ".patch")
		mismatch, err := observeWithPatch(ctx, project, task, source, dest+"-diag-"+name, patch, task.DiagnosticExpected[name])
		switch {
		case err != nil:
			details = append(details, name+": "+oneLine(err.Error()))
		case mismatch == "":
			fits++
			details = append(details, name+" as expected")
		default:
			details = append(details, name+": **"+oneLine(mismatch)+"**")
		}
	}
	return fmt.Sprintf("%d of %d as expected: %s", fits, len(patches), strings.Join(details, "; ")), fits == len(patches)
}

// observeWithPatch runs the hidden tests and the diagnostic on a patch and
// returns the first mismatch with the expectation, or "".
func observeWithPatch(ctx context.Context, project benchmark.Project, task benchmark.Task, source, dest, patch string, expected benchmark.DiagnosticExpectation) (string, error) {
	if err := benchmark.Prepare(ctx, project, task, source, dest); err != nil {
		return "", err
	}
	if err := benchmark.ApplyPatch(ctx, dest, patch); err != nil {
		return "", err
	}
	workspace, err := tools.NewWorkspace(dest)
	if err != nil {
		return "", err
	}
	classes, err := benchmark.CopyHiddenTests(task, dest)
	if err != nil {
		return "", err
	}
	if hidden := testing.Run(ctx, workspace, classes, 15*time.Minute); !passed(hidden) {
		return "the hidden tests do not pass on it (" + summary(hidden) + "), so it is no diagnostic case", nil
	}
	if _, err := benchmark.CopyTests(filepath.Join(task.Folder, task.Diagnostic), dest); err != nil {
		return "", err
	}
	benchmark.RemoveReport(dest)
	result := testing.Run(ctx, workspace, []string{task.DiagnosticTest}, 15*time.Minute)
	lines, _ := benchmark.ReadReport(dest)
	for _, line := range lines {
		if line.Kind == "report" && line.Name == "R2" {
			return expected.Check(line.Data), nil
		}
	}
	if expected.ContextStarted {
		return "no observation: " + oneLine(firstFailure(result)), nil
	}
	return "", nil // the context was expected not to start, and nothing was observed
}

// firstFailure is the text of the first test that did not pass, or the
// run's problem.
func firstFailure(result testing.Summary) string {
	if result.Problem != "" {
		return result.Problem
	}
	for _, method := range result.Methods {
		if method.Status != "passed" {
			return method.Message
		}
	}
	return "the diagnostic reported nothing"
}
