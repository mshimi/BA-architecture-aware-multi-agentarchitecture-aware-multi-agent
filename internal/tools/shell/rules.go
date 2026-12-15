// Package shell has run_command: one allow-listed program of the project's
// tool chain, run without a shell.
package shell

import (
	"fmt"
	"path/filepath"
	"slices"
	"strings"
)

// Rule says how one program may be run.
//
// The rules keep the model inside the project and away from tools that
// start other programs. They are not a sandbox: the project's tests and
// build scripts are code the model can change, and they run with the
// rights of the agent. A container behind the same tool can come later.
type Rule struct {
	Program string // what the model writes, e.g. "git"

	// Subcommands are the allowed first arguments (go, git). With Goals,
	// every argument that is not a flag must be one of them (Maven goals,
	// Gradle tasks). Empty: any arguments (gofmt).
	Subcommands []string
	Goals       bool

	// ValueFlags take the next argument as their value, e.g. Maven's
	// "-pl order"; that value is not a goal.
	ValueFlags []string

	// TaskPaths: a task may have a project path in front (Gradle ":order:test").
	TaskPaths bool

	// Forbidden are flags that are refused, without their dashes: flags
	// that start other programs or change settings outside the project.
	Forbidden []string

	// KeepEnd keeps the end of a long output (a build's summary is there)
	// instead of the start (git log).
	KeepEnd bool
}

// DefaultRules are the programs run_command runs unless the caller gives
// others: the Go and Java tool chains and the read-only part of git.
var DefaultRules = []Rule{
	{
		Program:     "go",
		Subcommands: []string{"build", "vet", "test", "list", "mod", "fmt", "doc", "env", "version"},
		// -exec, -toolexec, -vettool start other programs; go env -w and -u
		// change the user's Go settings.
		Forbidden: []string{"exec", "toolexec", "vettool", "w", "u"},
		KeepEnd:   true,
	},
	{
		Program: "gofmt",
	},
	{
		Program:     "git",
		Subcommands: []string{"log", "show", "diff", "status", "blame", "grep", "ls-files", "rev-parse", "shortlog", "describe"},
		// --output writes files; --ext-diff and -O start other programs.
		Forbidden: []string{"output", "ext-diff", "open-files-in-pager", "O"},
	},
	{
		Program: "mvn",
		Subcommands: []string{"clean", "validate", "compile", "test-compile", "test", "verify", "package",
			"dependency:tree", "dependency:list", "dependency:analyze", "help:effective-pom",
			// Formatters: a build that checks the format (e.g. Spotless in the
			// compile phase) tells the developer to run them.
			"spotless:apply", "spotless:check"},
		Goals:      true,
		ValueFlags: []string{"pl", "projects", "f", "file", "P", "activate-profiles", "T", "threads", "rf", "resume-from"},
		KeepEnd:    true,
	},
	{
		Program: "gradle",
		Subcommands: []string{"tasks", "projects", "dependencies", "properties", "clean", "classes", "testClasses",
			"compileJava", "compileTestJava", "compileKotlin", "compileTestKotlin", "test", "check", "assemble", "build",
			"spotlessApply", "spotlessCheck"},
		Goals:      true,
		ValueFlags: []string{"tests", "x", "exclude-task", "p", "project-dir"},
		TaskPaths:  true,
		// An init script is code from outside the project.
		Forbidden: []string{"I", "init-script"},
		KeepEnd:   true,
	},
}

// check says why the arguments are not allowed for the rule, or "".
func (r Rule) check(args []string) string {
	if len(r.Subcommands) > 0 && !r.Goals {
		if len(args) == 0 || !slices.Contains(r.Subcommands, args[0]) {
			return fmt.Sprintf("%s needs one of these as its first argument: %s", r.Program, strings.Join(r.Subcommands, ", "))
		}
	}
	valueNext := false
	for _, arg := range args {
		if message := outsideProject(arg); message != "" {
			return message
		}
		if valueNext {
			valueNext = false
			continue
		}
		if strings.HasPrefix(arg, "-") {
			name, _, _ := strings.Cut(strings.TrimLeft(arg, "-"), "=")
			if slices.Contains(r.Forbidden, name) {
				return fmt.Sprintf("the flag %s is not allowed with %s", arg, r.Program)
			}
			valueNext = slices.Contains(r.ValueFlags, name) && !strings.Contains(arg, "=")
			continue
		}
		if r.Goals && !r.allowedGoal(arg) {
			return fmt.Sprintf("%q is not allowed with %s; allowed are: %s", arg, r.Program, strings.Join(r.Subcommands, ", "))
		}
	}
	return ""
}

// allowedGoal checks one Maven goal or Gradle task.
func (r Rule) allowedGoal(goal string) bool {
	if r.TaskPaths && strings.Contains(goal, ":") {
		goal = goal[strings.LastIndex(goal, ":")+1:]
	}
	return slices.Contains(r.Subcommands, goal)
}

// outsideProject says when an argument, or the value of a flag, is a path
// that leads outside the project: absolute, or with "..".
func outsideProject(arg string) string {
	values := []string{arg}
	if _, value, found := strings.Cut(arg, "="); found {
		values = append(values, value)
	}
	for _, value := range values {
		absolute := filepath.IsAbs(value) || filepath.VolumeName(value) != "" ||
			strings.HasPrefix(value, "/") || strings.HasPrefix(value, `\`)
		parent := slices.Contains(strings.FieldsFunc(value, func(r rune) bool { return r == '/' || r == '\\' }), "..")
		if absolute || parent {
			return fmt.Sprintf("the argument %q leads outside the project; give paths relative to the project root", arg)
		}
	}
	return ""
}
