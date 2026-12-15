// Package build compiles the project with its own build tool and finds the
// compiler errors in the output. The testing package uses it to run tests.
package build

import (
	"context"
	"fmt"
	"os"
	"path/filepath"
	"regexp"
	"runtime"
	"strings"
	"time"

	"multi_agent/internal/tools"
)

// System is how a project is built and tested. Only these programs are
// ever run, with arguments the tools write themselves; the model only
// chooses which tests.
type System struct {
	Name    string // "maven", "gradle", "go"
	Program string // the program to run, e.g. "mvn" or "./mvnw"

	// Packages is what Go builds and tests: "./...", or "work" for all
	// modules of a go.work workspace, where "./..." finds only the root module.
	Packages string
}

// Detect finds the build system from the project's build file. A wrapper
// script in the project (mvnw, gradlew) is preferred, because it pins the
// version the project expects.
func Detect(root string) (System, string) {
	exists := func(name string) bool {
		_, err := os.Stat(filepath.Join(root, name))
		return err == nil
	}
	wrapper := func(unix, windows string) string {
		if runtime.GOOS == "windows" && exists(windows) {
			return filepath.Join(root, windows)
		}
		if runtime.GOOS != "windows" && exists(unix) {
			return filepath.Join(root, unix)
		}
		return ""
	}
	switch {
	case exists("pom.xml"):
		if program := wrapper("mvnw", "mvnw.cmd"); program != "" {
			return System{Name: "maven", Program: program}, ""
		}
		return System{Name: "maven", Program: "mvn"}, ""
	case exists("build.gradle") || exists("build.gradle.kts"):
		if program := wrapper("gradlew", "gradlew.bat"); program != "" {
			return System{Name: "gradle", Program: program}, ""
		}
		return System{Name: "gradle", Program: "gradle"}, ""
	case exists("go.work"):
		return System{Name: "go", Program: "go", Packages: "work"}, ""
	case exists("go.mod"):
		return System{Name: "go", Program: "go", Packages: "./..."}, ""
	}
	return System{}, "the project has no pom.xml, build.gradle, go.mod or go.work in its root folder, so the tools do not know how to build it"
}

// compileArgs are the arguments that compile the main and the test code.
func (s System) compileArgs() []string {
	switch s.Name {
	case "maven":
		return []string{"-B", "-q", "-Dstyle.color=never", "test-compile"}
	case "gradle":
		return []string{"--console=plain", "-q", "testClasses"}
	}
	// "go list -test -export" compiles every package and its tests, and
	// neither links nor runs them, so no TestMain starts a database. go vet
	// would compile them too, but it fails on findings in code that compiles.
	return []string{"list", "-test", "-export", "-f", "{{.ImportPath}}", s.Packages}
}

// maxOutput is how much of a build's output is kept: the end, where the
// summary is.
const maxOutput = 1 << 20 // 1 MB

// Run runs the build tool with the given arguments in the project. The
// message is set when the tool could not run or did not finish.
func (s System) Run(ctx context.Context, workspace *tools.Workspace, args []string, timeout time.Duration) (tools.CommandResult, string) {
	result, err := tools.Command{Dir: workspace.Root(), Timeout: timeout, MaxOutput: maxOutput, KeepLast: true, Name: s.Program, Args: args}.Run(ctx)
	switch {
	case err != nil:
		return result, fmt.Sprintf("%s is not installed or cannot be started: %v", s.Program, err)
	case result.TimedOut:
		return result, fmt.Sprintf("%s did not finish within %s and was stopped", s.Name, timeout)
	case strings.Contains(result.Stderr, "matched no packages"):
		return result, fmt.Sprintf("go found no packages in the project (%q matched none)", s.Packages)
	}
	result.Stdout = WithoutColors(result.Stdout)
	result.Stderr = WithoutColors(result.Stderr)
	return result, ""
}

// colorCode is a terminal color sequence, which some loggers print even
// when nobody reads them in a terminal; on Windows often without the
// escape character in front.
var colorCode = regexp.MustCompile(`\x1b\[[0-9;]*m|\[[0-9]{1,3}(;[0-9]{1,3})*m`)

// WithoutColors removes the color sequences from a text.
func WithoutColors(text string) string {
	return colorCode.ReplaceAllString(text, "")
}

// outputTailLines are shown when the reason of a failure is not found, at
// most outputTailBytes of them.
const (
	outputTailLines = 30
	outputTailBytes = 20 * 1024
)

// WriteOutputTail adds the last lines of a command's output to a report,
// when the report cannot say more precisely what went wrong. Very long
// lines are left out from the start, at a line, so the tail stays small.
func WriteOutputTail(text *strings.Builder, output string) {
	lines := tools.SplitLines(strings.TrimSpace(output))
	if len(lines) > outputTailLines {
		lines = lines[len(lines)-outputTailLines:]
	}
	tail, leftOut := tools.CutLines(strings.Join(lines, "\n")+"\n", outputTailBytes, tools.KeepTail)
	lines = tools.SplitLines(tail)
	fmt.Fprintf(text, "the last %d lines of the output:\n", len(lines))
	if leftOut > 0 {
		fmt.Fprintf(text, "\t(the first %d KB of these lines were left out)\n", (leftOut+1023)/1024)
	}
	for _, line := range lines {
		text.WriteString("\t" + line + "\n")
	}
}
