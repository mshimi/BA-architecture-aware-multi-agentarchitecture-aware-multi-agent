package main

import (
	"fmt"
	"os"
	"os/exec"
	"path/filepath"
	"strings"

	"multi_agent/internal/tools"
	"multi_agent/internal/tools/build"
)

// project is the manager's view of the project folder (manager.Project):
// the tools' workspace for the paths, and the build system for the form
// of the test names.
type project struct {
	workspace *tools.Workspace
	java      bool
}

// newProject looks at the project once. A project whose build system is
// not known counts as Java: the plans' test names are checked more, not
// less.
func newProject(workspace *tools.Workspace) project {
	system, _ := build.Detect(workspace.Root())
	return project{workspace: workspace, java: system.Name != "go"}
}

func (p project) Java() bool { return p.java }

// IsFile resolves the path inside the workspace, which refuses paths that
// lead out of the project or into build output.
func (p project) IsFile(path string) (found bool, refused string) {
	absolute, message := p.workspace.Resolve(path)
	if message != "" {
		return false, message
	}
	info, err := os.Stat(absolute)
	return err == nil && !info.IsDir(), ""
}

// checkFreshCopy makes sure a benchmark run starts from a fresh copy (see
// benchmark prepare): no uncommitted changes, and none of the hidden tests in
// the project yet. A copy that was used before may hold the hidden tests,
// and agents that can read them have an unfair advantage.
func checkFreshCopy(projectPath, hiddenFolder string) error {
	command := exec.Command("git", "status", "--porcelain")
	command.Dir = projectPath
	output, err := command.Output()
	if err != nil {
		return fmt.Errorf("the project is not a git repository; prepare a fresh copy with benchmark prepare: %w", err)
	}
	if changes := strings.TrimSpace(string(output)); changes != "" {
		lines := strings.Split(changes, "\n")
		if len(lines) > 5 {
			lines = append(lines[:5], "...")
		}
		return fmt.Errorf("the project is not a fresh copy, it has changes:\n%s\nprepare a new copy with benchmark prepare", strings.Join(lines, "\n"))
	}
	return filepath.WalkDir(hiddenFolder, func(path string, entry os.DirEntry, err error) error {
		if err != nil || entry.IsDir() {
			return err
		}
		relative, err := filepath.Rel(hiddenFolder, path)
		if err != nil {
			return err
		}
		if _, err := os.Stat(filepath.Join(projectPath, relative)); err == nil {
			return fmt.Errorf("the project already holds the hidden test %s; prepare a new copy with benchmark prepare", filepath.ToSlash(relative))
		}
		return nil
	})
}

// projectCommit is the commit the project is at, or "" when it is not a git
// repository.
func projectCommit(projectPath string) string {
	command := exec.Command("git", "rev-parse", "HEAD")
	command.Dir = projectPath
	output, err := command.Output()
	if err != nil {
		return ""
	}
	return strings.TrimSpace(string(output))
}
