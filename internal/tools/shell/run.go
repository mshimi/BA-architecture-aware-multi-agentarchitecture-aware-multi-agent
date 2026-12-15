package shell

import (
	"context"
	"encoding/json"
	"fmt"
	"strings"
	"time"

	"multi_agent/internal/tools"
	"multi_agent/internal/tools/build"
)

// Limits of run_command.
const (
	defaultTimeout = 2 * time.Minute
	maxTimeout     = 30 * time.Minute
	maxOutput      = 16 << 10 // 16 KB of stdout and of stderr each
	maxArgs        = 50
)

// wrapperOf names the build system whose wrapper script (mvnw, gradlew)
// runs instead of the installed program, as run_tests does.
var wrapperOf = map[string]string{"mvn": "maven", "gradle": "gradle"}

// RunCommand is run_command: one program of the allow-list, in the
// project folder.
type RunCommand struct {
	Workspace *tools.Workspace

	// Rules are the programs that may run; nil means DefaultRules.
	Rules []Rule

	// AfterChange is called after every command, because commands like
	// "gofmt -w" or "go mod tidy" change files. Optional.
	AfterChange func()
}

func (RunCommand) Name() string                 { return "run_command" }
func (RunCommand) Capability() tools.Capability { return tools.CapabilityExecute }

func (c RunCommand) Description() string {
	var programs []string
	for _, rule := range c.rules() {
		if len(rule.Subcommands) > 0 {
			programs = append(programs, fmt.Sprintf("%s (%s)", rule.Program, strings.Join(rule.Subcommands, ", ")))
		} else {
			programs = append(programs, rule.Program)
		}
	}
	return "Runs one program in the project folder and shows its exit code and output. There is no shell: " +
		"no pipes, redirects, wildcards or variables; give the program and each argument separately. " +
		"Use build_validate and run_tests to compile and test; use this for everything else of the tool chain. " +
		"Allowed: " + strings.Join(programs, "; ") + "."
}

func (RunCommand) Schema() tools.Schema {
	return tools.Object(map[string]tools.Schema{
		"command": tools.String("The program, e.g. \"go\" or \"git\"."),
		"args": tools.Array(fmt.Sprintf("The arguments, each on its own, e.g. [\"mod\", \"why\", \"github.com/lib/pq\"]; at most %d. Paths relative to the project root.", maxArgs),
			tools.String("One argument.")),
		"timeout_seconds": tools.Integer(fmt.Sprintf("Stop the program after this many seconds; default %d, at most %d.",
			int(defaultTimeout.Seconds()), int(maxTimeout.Seconds())), 1),
	}, "command")
}

func (c RunCommand) rules() []Rule {
	if c.Rules == nil {
		return DefaultRules
	}
	return c.Rules
}

func (c RunCommand) Call(ctx context.Context, args json.RawMessage) tools.Result {
	var input struct {
		Command        string   `json:"command"`
		Args           []string `json:"args"`
		TimeoutSeconds int      `json:"timeout_seconds"`
	}
	if message, ok := tools.DecodeArguments(args, &input); !ok {
		return tools.ErrorResult(message)
	}
	if len(input.Args) > maxArgs {
		return tools.ErrorResult(fmt.Sprintf("give at most %d arguments", maxArgs))
	}
	rule, found := c.rule(input.Command)
	if !found {
		var names []string
		for _, rule := range c.rules() {
			names = append(names, rule.Program)
		}
		return tools.ErrorResult(fmt.Sprintf("%q may not run; the programs are: %s. Give the program alone in command and its arguments in args",
			input.Command, strings.Join(names, ", ")))
	}
	if message := rule.check(input.Args); message != "" {
		return tools.ErrorResult(message)
	}
	timeout := defaultTimeout
	if input.TimeoutSeconds > 0 {
		timeout = min(time.Duration(input.TimeoutSeconds)*time.Second, maxTimeout)
	}

	program := rule.Program
	if system, message := build.Detect(c.Workspace.Root()); message == "" && system.Name == wrapperOf[rule.Program] {
		program = system.Program // the project's mvnw or gradlew
	}
	result, err := tools.Command{Dir: c.Workspace.Root(), Timeout: timeout, MaxOutput: maxOutput, KeepLast: rule.KeepEnd,
		Name: program, Args: input.Args}.Run(ctx)
	if c.AfterChange != nil {
		c.AfterChange()
	}
	if err != nil {
		return tools.ErrorResult(fmt.Sprintf("%s is not installed or cannot be started: %v", rule.Program, err))
	}
	return tools.Result{Content: report(rule, input.Args, result, timeout), IsError: result.TimedOut}
}

// rule finds the rule of a program.
func (c RunCommand) rule(program string) (Rule, bool) {
	for _, rule := range c.rules() {
		if rule.Program == program {
			return rule, true
		}
	}
	return Rule{}, false
}

// report shows the command, how it ended, and its output.
func report(rule Rule, args []string, result tools.CommandResult, timeout time.Duration) string {
	var text strings.Builder
	fmt.Fprintf(&text, "$ %s %s\n", rule.Program, strings.Join(args, " "))
	if result.TimedOut {
		fmt.Fprintf(&text, "stopped after %s; the output so far:\n", timeout)
	} else {
		fmt.Fprintf(&text, "exit code %d\n", result.ExitCode)
	}
	stdout, stderr := result.Stdout, result.Stderr
	if result.Cut {
		stdout = wholeLines(stdout, rule.KeepEnd)
		stderr = wholeLines(stderr, rule.KeepEnd)
	}
	stdout = strings.TrimRight(build.WithoutColors(stdout), "\r\n")
	stderr = strings.TrimRight(build.WithoutColors(stderr), "\r\n")
	if stdout != "" {
		text.WriteString(stdout + "\n")
	}
	if stderr != "" {
		text.WriteString("stderr:\n" + stderr + "\n")
	}
	if stdout == "" && stderr == "" {
		text.WriteString("(no output)\n")
	}
	if result.Cut {
		part := "start"
		if rule.KeepEnd {
			part = "end"
		}
		fmt.Fprintf(&text, "NOTE: the output was longer than %d KB; only its %s is shown\n", maxOutput>>10, part)
	}
	return text.String()
}

// Limit is a safety net: run_command keeps 16 KB of each stream itself.
func (RunCommand) Limit() tools.Limit {
	return tools.Limit{MaxBytes: 2*maxOutput + 8<<10, Keep: tools.KeepHead}
}

// wholeLines drops the partial line a byte cut left in a stream that
// reached maxOutput: the first line when the end was kept, the last line
// when the start was kept. A shorter stream was not cut and stays.
func wholeLines(stream string, keptEnd bool) string {
	if len(stream) < maxOutput {
		return stream
	}
	if keptEnd {
		if i := strings.IndexByte(stream, '\n'); i >= 0 {
			return stream[i+1:]
		}
		return stream
	}
	if i := strings.LastIndexByte(stream, '\n'); i >= 0 {
		return stream[:i+1]
	}
	return stream
}
