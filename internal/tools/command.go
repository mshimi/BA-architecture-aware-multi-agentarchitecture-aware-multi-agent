package tools

import (
	"bytes"
	"context"
	"errors"
	"fmt"
	"os"
	"os/exec"
	"time"
)

// Command is one program the tools run: never through a shell, always in a
// given folder, with a timeout and a limit on the output kept.
type Command struct {
	Dir       string
	Timeout   time.Duration
	MaxOutput int  // bytes kept of stdout and of stderr each
	KeepLast  bool // keep the last MaxOutput bytes instead of the first: a build's summary is at its end
	Name      string
	Args      []string
}

// CommandResult is what a command printed and how it ended.
type CommandResult struct {
	Stdout   string
	Stderr   string
	ExitCode int  // -1 when the program did not run or was stopped
	Cut      bool // output was longer than MaxOutput
	TimedOut bool
}

// Run starts the program and waits for it. err is set only when the
// program could not be started at all, e.g. when it is not installed.
func (c Command) Run(ctx context.Context) (CommandResult, error) {
	ctx, cancel := context.WithTimeout(ctx, c.Timeout)
	defer cancel()

	process := exec.CommandContext(ctx, c.Name, c.Args...)
	process.Dir = c.Dir
	// No pager, no prompts, no colors, English messages.
	process.Env = append(os.Environ(), "GIT_PAGER=cat", "PAGER=cat", "GIT_TERMINAL_PROMPT=0", "LC_ALL=C", "NO_COLOR=1")
	stdout := &limitedBuffer{limit: c.MaxOutput, keepLast: c.KeepLast}
	stderr := &limitedBuffer{limit: c.MaxOutput, keepLast: c.KeepLast}
	process.Stdout = stdout
	process.Stderr = stderr
	// On a timeout, stop the program and every program it started: mvn
	// starts java, go test starts the test binary. Killing only the first
	// would leave the others running.
	startOwnGroup(process)
	process.Cancel = func() error { return killTree(process) }
	process.WaitDelay = 10 * time.Second // do not wait forever for output of programs that are left

	err := process.Run()
	result := CommandResult{
		Stdout:   stdout.String(),
		Stderr:   stderr.String(),
		ExitCode: process.ProcessState.ExitCode(),
		Cut:      stdout.cut || stderr.cut,
		TimedOut: ctx.Err() == context.DeadlineExceeded,
	}
	var exitError *exec.ExitError
	if err != nil && !errors.As(err, &exitError) && !result.TimedOut {
		return result, fmt.Errorf("%s could not be started: %w", c.Name, err)
	}
	return result, nil
}

// limitedBuffer keeps the first limit bytes written to it, or the last
// ones with keepLast.
type limitedBuffer struct {
	bytes.Buffer
	limit    int
	keepLast bool
	cut      bool
}

func (b *limitedBuffer) Write(p []byte) (int, error) {
	if b.keepLast {
		b.Buffer.Write(p)
		if extra := b.Len() - b.limit; extra > 0 {
			b.Next(extra)
			b.cut = true
		}
		return len(p), nil
	}
	room := b.limit - b.Len()
	if room <= 0 {
		b.cut = b.cut || len(p) > 0
		return len(p), nil
	}
	if len(p) > room {
		b.Buffer.Write(p[:room])
		b.cut = true
		return len(p), nil
	}
	return b.Buffer.Write(p)
}
