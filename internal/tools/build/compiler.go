package build

import (
	"fmt"
	"path/filepath"
	"regexp"
	"strings"

	"multi_agent/internal/tools"
)

// CompilerError is one error of the compiler, where it is.
type CompilerError struct {
	File    string // relative to the project root
	Line    int
	Column  int
	Message string
}

func (c CompilerError) String() string {
	if c.Column > 0 {
		return fmt.Sprintf("%s:%d:%d: %s", c.File, c.Line, c.Column, c.Message)
	}
	return fmt.Sprintf("%s:%d: %s", c.File, c.Line, c.Message)
}

var (
	// Maven: [ERROR] /abs/src/main/java/A.java:[12,8] cannot find symbol
	mavenError = regexp.MustCompile(`^\[ERROR\] (.+\.(?:java|kt)):\[(\d+),(\d+)\] (.+)$`)
	// Gradle and javac: /abs/src/main/java/A.java:12: error: cannot find symbol
	javacError = regexp.MustCompile(`^(.+\.(?:java|kt)):(\d+): error: (.+)$`)
	// Go: ./order/service.go:12:8: undefined: x
	goError = regexp.MustCompile(`^(.+\.go):(\d+):(\d+): (.+)$`)

	windowsURLPath = regexp.MustCompile(`^/[A-Za-z]:/`)
)

// CompilerErrors finds the compiler errors in a build's output, with paths
// relative to the project root, each once, in order. The "symbol:" and
// "location:" lines javac prints below "cannot find symbol" are added to
// the message: they name what is missing.
func CompilerErrors(output string, workspace *tools.Workspace) []CompilerError {
	var errors []CompilerError
	seen := map[string]bool{}
	last := -1 // the error that the next symbol and location lines belong to
	for _, line := range tools.SplitLines(output) {
		line = strings.TrimSpace(line)
		line = strings.TrimPrefix(strings.TrimPrefix(line, "vet.exe: "), "vet: ") // go vet names itself first
		detail := strings.TrimSpace(strings.TrimPrefix(line, "[ERROR]"))
		if last >= 0 && (strings.HasPrefix(detail, "symbol:") || strings.HasPrefix(detail, "location:")) {
			errors[last].Message += "; " + strings.Join(strings.Fields(detail), " ")
			continue
		}
		var found CompilerError
		if match := mavenError.FindStringSubmatch(line); match != nil {
			found = CompilerError{File: match[1], Message: match[4]}
			fmt.Sscan(match[2], &found.Line)
			fmt.Sscan(match[3], &found.Column)
		} else if match := javacError.FindStringSubmatch(line); match != nil {
			found = CompilerError{File: match[1], Message: match[3]}
			fmt.Sscan(match[2], &found.Line)
		} else if match := goError.FindStringSubmatch(line); match != nil {
			found = CompilerError{File: match[1], Message: match[4]}
			fmt.Sscan(match[2], &found.Line)
			fmt.Sscan(match[3], &found.Column)
		} else {
			continue
		}
		if found.Message == "too many errors" {
			continue // the Go compiler stops counting; it is not an error of its own
		}
		found.File = projectPath(found.File, workspace)
		last = -1
		if !seen[found.String()] {
			seen[found.String()] = true
			errors = append(errors, found)
			last = len(errors) - 1
		}
	}
	return errors
}

// maxCompilerErrors is how many compiler errors a report lists.
const maxCompilerErrors = 30

// WriteCompilerErrors adds the compiler errors to a report.
func WriteCompilerErrors(text *strings.Builder, errors []CompilerError) {
	fmt.Fprintf(text, "%d compiler errors\n", len(errors))
	for i, problem := range errors {
		if i == maxCompilerErrors {
			fmt.Fprintf(text, "... and %d more\n", len(errors)-maxCompilerErrors)
			break
		}
		text.WriteString(problem.String() + "\n")
	}
}

// projectPath turns a path from a tool's output into one relative to the
// project root, as the model knows the files.
func projectPath(path string, workspace *tools.Workspace) string {
	path = strings.TrimPrefix(path, "./")
	if windowsURLPath.MatchString(path) {
		path = path[1:] // Maven on Windows writes /C:/Users/...
	}
	if filepath.IsAbs(path) {
		if resolved, err := filepath.EvalSymlinks(path); err == nil {
			path = resolved
		}
		return workspace.Relative(path)
	}
	return filepath.ToSlash(path)
}
