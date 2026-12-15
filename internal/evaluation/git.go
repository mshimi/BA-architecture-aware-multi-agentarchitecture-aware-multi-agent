package evaluation

import (
	"context"
	"strings"
	"time"

	"multi_agent/internal/tools"
)

// git runs one git command in the project and returns its output, or the
// problem.
func git(ctx context.Context, root string, args ...string) (string, string) {
	result, err := tools.Command{Dir: root, Timeout: time.Minute, MaxOutput: 1 << 20, Name: "git",
		Args: append([]string{"-c", "core.quotepath=false"}, args...)}.Run(ctx)
	if err != nil {
		return "", err.Error()
	}
	if result.ExitCode != 0 {
		return "", strings.TrimSpace(result.Stderr)
	}
	return result.Stdout, ""
}
