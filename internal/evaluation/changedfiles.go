package evaluation

import (
	"context"
	"path/filepath"
	"sort"
	"strings"

	"multi_agent/internal/tools"
)

// changedFiles lists the files the team changed, relative to the project:
// edited are the committed files that differ from the last commit (changed
// or deleted), created the new ones. Build output and other skipped folders
// are left out. A moved file is both: its old path deleted, its new one
// created.
func (e Evaluator) changedFiles(ctx context.Context) (edited, created []string, problem string) {
	changed, problem := git(ctx, e.Workspace.Root(), "diff", "--name-only", "--relative", "HEAD")
	if problem != "" {
		return nil, nil, problem
	}
	untracked, problem := git(ctx, e.Workspace.Root(), "ls-files", "--others", "--exclude-standard")
	if problem != "" {
		return nil, nil, problem
	}
	return projectFiles(changed), projectFiles(untracked), ""
}

// CreatedFiles lists the files the team created in the project: new files
// that are not committed. The team manager uses it to tell a failing test
// the team wrote itself from a failure in an existing test.
func CreatedFiles(ctx context.Context, workspace *tools.Workspace) []string {
	untracked, problem := git(ctx, workspace.Root(), "ls-files", "--others", "--exclude-standard")
	if problem != "" {
		return nil
	}
	return projectFiles(untracked)
}

// projectFiles turns git's file list into sorted, distinct paths without
// the skipped folders (build output).
func projectFiles(lines string) []string {
	seen := map[string]bool{}
	var files []string
	for _, line := range tools.SplitLines(lines) {
		path := strings.TrimSpace(line)
		if path == "" || seen[path] || inSkippedFolder(path) {
			continue
		}
		seen[path] = true
		files = append(files, path)
	}
	sort.Strings(files)
	return files
}

func inSkippedFolder(path string) bool {
	for _, part := range strings.Split(filepath.ToSlash(path), "/") {
		if tools.SkippedFolder(part) {
			return true
		}
	}
	return false
}
