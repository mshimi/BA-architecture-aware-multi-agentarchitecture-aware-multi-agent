package trace

import (
	"context"
	"fmt"
	"strings"
	"time"

	"multi_agent/internal/tools"
)

// Limits of the git commands that write the patch.
const (
	gitTimeout   = time.Minute
	gitMaxOutput = 16 << 20 // bytes of stdout and of stderr kept: a patch of a whole feature
)

// Diff returns what changed in a git project since its last commit, as one
// patch: the changed files, and the new files git does not ignore.
func Diff(ctx context.Context, project string) (string, error) {
	changed, err := git(ctx, project, "diff", "HEAD")
	if err != nil {
		return "", err
	}
	newFiles, err := git(ctx, project, "ls-files", "--others", "--exclude-standard")
	if err != nil {
		return "", err
	}
	var patch strings.Builder
	patch.WriteString(changed)
	for _, file := range strings.Split(strings.TrimSpace(newFiles), "\n") {
		if file == "" {
			continue
		}
		added, err := git(ctx, project, "diff", "--no-index", "--", "/dev/null", file)
		if err != nil {
			return "", err
		}
		patch.WriteString(added)
	}
	return patch.String(), nil
}

// git runs git in a folder and returns its output. Exit code 1 is output
// too: git diff ends with it when the files differ, which a new file
// against /dev/null always does.
func git(ctx context.Context, dir string, args ...string) (string, error) {
	result, err := tools.Command{Dir: dir, Timeout: gitTimeout, MaxOutput: gitMaxOutput, Name: "git", Args: args}.Run(ctx)
	if err != nil {
		return "", fmt.Errorf("git %s: %w", strings.Join(args, " "), err)
	}
	if result.ExitCode != 0 && result.ExitCode != 1 {
		return "", fmt.Errorf("git %s: exit code %d: %s", strings.Join(args, " "), result.ExitCode, strings.TrimSpace(result.Stderr))
	}
	if result.Cut {
		return "", fmt.Errorf("git %s: the output is longer than %d bytes", strings.Join(args, " "), gitMaxOutput)
	}
	return result.Stdout, nil
}
