package evaluation

import (
	"context"
	"errors"
	"strings"
	"time"

	"multi_agent/internal/benchmark"
	ri "multi_agent/internal/repositoryintelligence"
	"multi_agent/internal/tools/build"
)

// Evaluate checks the project after a task. before are the violations
// before it (see Violations); planned are the files the plans named, the
// first plan and the repairs: the paths the team was meant to change and
// the targets of its moves. For a benchmark task with properties the
// verdict fields are filled too (see judge).
func (e Evaluator) Evaluate(ctx context.Context, before []string, planned []string) Quality {
	start := time.Now()
	var quality Quality
	var problems []string

	// The team's changes, before the hidden tests are added.
	edited, created, problem := e.changedFiles(ctx)
	if problem != "" {
		problems = append(problems, "changed files: "+problem)
	}
	quality.ChangedFiles = projectFiles(strings.Join(edited, "\n") + "\n" + strings.Join(created, "\n"))
	quality.ConfigurationTouched = configurationTouched(quality.ChangedFiles)
	plannedSet := plannedPaths(planned)
	quality.PlannedFiles = len(plannedSet)
	quality.UnplannedEdits = notIn(edited, plannedSet)
	quality.UnplannedNew = notIn(created, plannedSet)

	// The build as the team left it.
	compiled := build.Compile(ctx, e.Workspace)
	quality.BuildOK = compiled.OK
	quality.CompilerErrors = len(compiled.Errors)
	if compiled.Problem != "" {
		problems = append(problems, "build: "+compiled.Problem)
	}

	if e.HiddenTests != "" {
		hidden, err := benchmark.CopyTests(e.HiddenTests, e.Workspace.Root())
		if err != nil {
			problems = append(problems, "hidden tests: "+err.Error())
		}
		quality.HiddenTests = hidden
	}
	if compiled.OK {
		runs := e.runTests(ctx, &quality, &problems)
		if e.Task != nil && len(e.Task.Properties) > 0 {
			e.judge(ctx, &quality, runs)
		}
	}

	// A project without architecture rules (e.g. plain Go) cannot break
	// any; that is no problem, the check is just not done.
	after, err := e.Violations(ctx)
	switch {
	case err == nil:
		quality.ArchitectureChecked = true
	case !errors.Is(err, ri.ErrNotSupported):
		problems = append(problems, "architecture: "+err.Error())
	}
	quality.ViolationsBefore, quality.ViolationsAfter = len(before), len(after)
	quality.ViolationsAfterList = after
	known := map[string]bool{}
	for _, violation := range before {
		known[violation] = true
	}
	for _, violation := range after {
		if !known[violation] {
			quality.NewViolations = append(quality.NewViolations, violation)
		}
	}

	quality.Problem = strings.Join(problems, "; ")
	quality.Seconds = time.Since(start).Seconds()
	return quality
}
