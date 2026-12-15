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

// checkWrongSolutions applies each wrong solution to a new copy of the
// project and checks that it is caught. It returns a cell for the table,
// e.g. "3 of 3 caught: keeps-old-method by BenchmarkC2Tests; ...".
func checkWrongSolutions(ctx context.Context, project benchmark.Project, task benchmark.Task, source, dest string) (string, bool) {
	patches, err := benchmark.WrongSolutions(task)
	if err != nil {
		return oneLine(err.Error()), false
	}
	if len(patches) == 0 {
		return "–", true
	}
	caught := 0
	var details []string
	for _, patch := range patches {
		name := strings.TrimSuffix(filepath.Base(patch), ".patch")
		by, problem, err := catchWrongSolution(ctx, project, task, source, dest+"-wrong-"+name, patch)
		switch {
		case err != nil:
			details = append(details, name+": "+oneLine(err.Error()))
		case by == "":
			details = append(details, name+": **"+problem+"**")
		default:
			caught++
			details = append(details, name+" by "+by)
		}
	}
	return fmt.Sprintf("%d of %d caught: %s", caught, len(patches), strings.Join(details, "; ")), caught == len(patches)
}

// catchWrongSolution runs the hidden tests and the project's architecture
// tests on a wrong solution. It returns what caught it, or why nothing did.
func catchWrongSolution(ctx context.Context, project benchmark.Project, task benchmark.Task, source, dest, patch string) (by, problem string, err error) {
	if err := benchmark.Prepare(ctx, project, task, source, dest); err != nil {
		return "", "", err
	}
	if err := benchmark.ApplyPatch(ctx, dest, patch); err != nil {
		return "", "", err
	}
	workspace, err := tools.NewWorkspace(dest)
	if err != nil {
		return "", "", err
	}
	hidden, err := benchmark.CopyHiddenTests(task, dest)
	if err != nil {
		return "", "", err
	}
	benchmark.RemoveReport(dest)
	result := testing.Run(ctx, workspace, append(hidden, architectureChecks...), 15*time.Minute)
	lines, _ := benchmark.ReadReport(dest)
	by, problem = judgeWrongSolution(task, strings.TrimSuffix(filepath.Base(patch), ".patch"), result, lines)
	return by, problem, nil
}

// judgeWrongSolution says what caught a wrong solution, or why nothing did.
// A task that names the catchers of the patch (wrong_solutions_caught_by)
// is judged by method: the patch must compile, and one of the named methods
// must fail its assertion — for a behaviour method after it reached the
// operation stage, otherwise the fixture died and the mutation was never
// tested ("mutation not reached"). A task without named catchers is judged
// by class, as before: any failing class, the compiler or the build.
func judgeWrongSolution(task benchmark.Task, name string, result testing.Summary, lines []benchmark.ReportLine) (by, problem string) {
	catchers := task.WrongSolutionsCaughtBy[name]
	if len(catchers) == 0 {
		return judgeByClass(result)
	}
	switch {
	case result.CompilerErrors > 0:
		return "", "does not compile"
	case result.Problem != "":
		return "", "the tests did not run: " + oneLine(result.Problem)
	}
	var caught, missed []string
	for _, catcher := range catchers {
		class, method, _ := strings.Cut(catcher, "#")
		found, ok := result.Method(class, method)
		stage := benchmark.LastStage(lines, class, method)
		switch {
		case !ok:
			missed = append(missed, catcher+" did not run")
		case found.Status == "passed":
			missed = append(missed, catcher+" passed")
		case found.Status != "failed":
			missed = append(missed, catcher+" ended with an "+found.Status+", not an assertion")
		case benchmark.IsBehaviourClass(class) && benchmark.StageRank(stage) < benchmark.StageRank(benchmark.StageOperation):
			missed = append(missed, "mutation not reached by "+catcher+" ("+stageOrNone(stage)+")")
		default:
			caught = append(caught, catcher+" ("+stageOrNone(stage)+")")
		}
	}
	if len(caught) == 0 {
		return "", strings.Join(missed, "; ")
	}
	by = strings.Join(caught, ", ")
	if len(missed) > 0 {
		by += "; not by " + strings.Join(missed, "; ")
	}
	return by, ""
}

// judgeByClass is the rule for tasks without named catchers.
func judgeByClass(result testing.Summary) (by, problem string) {
	switch {
	case result.CompilerErrors > 0:
		return "the compiler", ""
	case result.Failed+result.Errors > 0:
		return strings.Join(result.FailedClasses(), ", "), ""
	case result.Problem != "":
		return "", "the tests did not run: " + oneLine(result.Problem)
	case result.Tests == 0 && result.ExitCode != 0:
		// e.g. the format check of the build; the team's result would fail
		// the same way
		return "the build (no test ran)", ""
	}
	return "", "not caught"
}

func stageOrNone(stage string) string {
	if stage == "" {
		return "no stage"
	}
	return stage
}
