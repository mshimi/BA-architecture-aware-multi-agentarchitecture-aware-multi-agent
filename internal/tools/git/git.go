// Package git has git_status and git_diff: what changed since the last
// commit.
package git

import (
	"context"
	"encoding/json"
	"fmt"
	"strings"
	"time"

	"multi_agent/internal/tools"
)

// gitTimeout and gitOutput limit every git call: git status and diff are
// fast, and the model never needs megabytes of diff at once.
const (
	gitTimeout = 30 * time.Second
	gitOutput  = 64 << 10 // 64 KB
)

// git runs one git command in the project folder.
func git(ctx context.Context, workspace *tools.Workspace, args ...string) (tools.CommandResult, string) {
	args = append([]string{"-c", "core.quotepath=false", "-c", "color.ui=false"}, args...)
	result, err := tools.Command{Dir: workspace.Root(), Timeout: gitTimeout, MaxOutput: gitOutput, Name: "git", Args: args}.Run(ctx)
	switch {
	case err != nil:
		return result, "git is not installed or cannot be started: " + err.Error()
	case result.TimedOut:
		return result, fmt.Sprintf("git did not answer within %s", gitTimeout)
	case result.ExitCode != 0 && strings.Contains(result.Stderr, "not a git repository"):
		return result, "the project is not a git repository, so there is no status or diff; read_file shows the files"
	case result.ExitCode != 0:
		return result, "git failed: " + strings.TrimSpace(result.Stderr)
	}
	return result, ""
}

// --- git_status --------------------------------------------------------------

// Status shows the branch and the files that changed since the last commit.
type Status struct {
	Workspace *tools.Workspace
}

func (Status) Name() string                 { return "git_status" }
func (Status) Capability() tools.Capability { return tools.CapabilityRead }

func (Status) Description() string {
	return "Shows the git branch and the changed files of the project since the last commit: " +
		"M changed, A added, D deleted, R renamed, ?? new and not yet added to git. Paths are relative to the project root."
}

func (Status) Schema() tools.Schema {
	return tools.Object(map[string]tools.Schema{})
}

func (g Status) Call(ctx context.Context, args json.RawMessage) tools.Result {
	var input struct{}
	if message, ok := tools.DecodeArguments(args, &input); !ok {
		return tools.ErrorResult(message)
	}
	prefix, message := git(ctx, g.Workspace, "rev-parse", "--show-prefix")
	if message != "" {
		return tools.ErrorResult(message)
	}
	status, message := git(ctx, g.Workspace, "status", "--porcelain=v1", "--branch", "--untracked-files=all", "--", ".")
	if message != "" {
		return tools.ErrorResult(message)
	}

	// The project may be a folder inside the repository; git shows paths
	// from the repository's root, the model knows them from the project's.
	folder := strings.TrimSpace(prefix.Stdout)
	var branch string
	var files []string
	for _, line := range tools.SplitLines(status.Stdout) {
		switch {
		case strings.HasPrefix(line, "## "):
			branch = strings.TrimPrefix(line, "## ")
		case len(line) > 3:
			files = append(files, line[:2]+" "+strings.TrimPrefix(line[3:], folder))
		}
	}

	var text strings.Builder
	fmt.Fprintf(&text, "branch %s\n", branch)
	if len(files) == 0 {
		text.WriteString("no changes since the last commit\n")
	} else {
		fmt.Fprintf(&text, "%d changed files\n", len(files))
		for _, file := range files {
			text.WriteString(file + "\n")
		}
	}
	return tools.Result{Content: text.String()}
}

// --- git_diff ----------------------------------------------------------------

// Diff shows what changed since the last commit, as a unified diff.
type Diff struct {
	Workspace *tools.Workspace
}

func (Diff) Name() string                 { return "git_diff" }
func (Diff) Capability() tools.Capability { return tools.CapabilityRead }

func (Diff) Description() string {
	return "Shows the changes of the project's files since the last commit as a unified diff, or with stat only " +
		"the changed files and line counts. New files that git does not track yet are not in the diff; git_status lists them."
}

func (Diff) Schema() tools.Schema {
	return tools.Object(map[string]tools.Schema{
		"path":      tools.String("Only this file or folder, relative to the project root."),
		"staged":    tools.Boolean("Show the changes added with git add, instead of those not yet added."),
		"stat_only": tools.Boolean("Show only the changed files and how many lines changed."),
	})
}

func (g Diff) Call(ctx context.Context, args json.RawMessage) tools.Result {
	var input struct {
		Path     string `json:"path"`
		Staged   bool   `json:"staged"`
		StatOnly bool   `json:"stat_only"`
	}
	if message, ok := tools.DecodeArguments(args, &input); !ok {
		return tools.ErrorResult(message)
	}
	path := "."
	if strings.TrimSpace(input.Path) != "" {
		absolute, message := g.Workspace.Resolve(input.Path)
		if message != "" {
			return tools.ErrorResult(message)
		}
		path = g.Workspace.Relative(absolute)
	}

	// --relative shows the paths from the project folder and keeps the
	// diff inside it.
	gitArgs := []string{"diff", "--no-ext-diff", "--relative"}
	if input.Staged {
		gitArgs = append(gitArgs, "--cached")
	}
	if input.StatOnly {
		gitArgs = append(gitArgs, "--stat")
	}
	gitArgs = append(gitArgs, "--", path)
	diff, message := git(ctx, g.Workspace, gitArgs...)
	if message != "" {
		return tools.ErrorResult(message)
	}
	content := diff.Stdout
	if strings.TrimSpace(content) == "" {
		content = "no changes"
		if !input.Staged {
			content += " (new files that git does not track yet are listed by git_status)"
		}
		return tools.Result{Content: content + "\n"}
	}
	if diff.Cut {
		content = wholeHunks(content)
		content += fmt.Sprintf("\nNOTE: the diff was cut after %d KB, before the next file or hunk; ask for one path, or use stat_only for the overview\n", gitOutput>>10)
	}
	return tools.Result{Content: content}
}

// Limit: git_diff cuts its own output at a hunk (see wholeHunks); the
// catalog's cap is a safety net above it.
func (Diff) Limit() tools.Limit {
	return tools.Limit{MaxBytes: gitOutput + 1024, Keep: tools.KeepHead, Notice: "give a path to see one file's diff"}
}

// wholeHunks drops the last, incomplete hunk of a cut diff: the diff ends
// before the last line that starts a file ("diff --git") or a hunk ("@@").
// A diff with no such line after its start is returned as it is.
func wholeHunks(diff string) string {
	lines := strings.SplitAfter(diff, "\n")
	for i := len(lines) - 1; i > 0; i-- {
		if strings.HasPrefix(lines[i], "diff --git ") || strings.HasPrefix(lines[i], "@@") {
			return strings.Join(lines[:i], "")
		}
	}
	return diff
}
