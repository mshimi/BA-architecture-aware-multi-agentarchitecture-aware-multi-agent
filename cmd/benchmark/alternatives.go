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

// checkAlternatives applies each alternative repair to a new copy of the
// project and checks that the whole suite and the hidden tests pass: the
// hidden tests must accept every correct repair, not only the reference.
// It returns a cell for the table.
func checkAlternatives(ctx context.Context, project benchmark.Project, task benchmark.Task, source, dest string) (string, bool) {
	patches, err := benchmark.Alternatives(task)
	if err != nil {
		return oneLine(err.Error()), false
	}
	if len(patches) == 0 {
		return "–", true
	}
	passes := 0
	var details []string
	for _, patch := range patches {
		name := strings.TrimSuffix(filepath.Base(patch), ".patch")
		all, hidden, err := runWithPatch(ctx, project, task, source, dest+"-alt-"+name, patch)
		switch {
		case err != nil:
			details = append(details, name+": "+oneLine(err.Error()))
		case passed(all) && passed(hidden):
			passes++
			details = append(details, name+" passes")
		default:
			details = append(details, fmt.Sprintf("%s **fails** (all: %s; hidden: %s)", name, summary(all), summary(hidden)))
		}
	}
	return fmt.Sprintf("%d of %d pass: %s", passes, len(patches), strings.Join(details, "; ")), passes == len(patches)
}

// runWithPatch prepares the task, applies a patch and runs the whole suite
// and the hidden tests on it.
func runWithPatch(ctx context.Context, project benchmark.Project, task benchmark.Task, source, dest, patch string) (all, hidden testing.Summary, err error) {
	if err := benchmark.Prepare(ctx, project, task, source, dest); err != nil {
		return all, hidden, err
	}
	if err := benchmark.ApplyPatch(ctx, dest, patch); err != nil {
		return all, hidden, err
	}
	workspace, err := tools.NewWorkspace(dest)
	if err != nil {
		return all, hidden, err
	}
	classes, err := benchmark.CopyHiddenTests(task, dest)
	if err != nil {
		return all, hidden, err
	}
	all = testing.Run(ctx, workspace, nil, 30*time.Minute)
	hidden = testing.Run(ctx, workspace, classes, 15*time.Minute)
	return all, hidden, nil
}
