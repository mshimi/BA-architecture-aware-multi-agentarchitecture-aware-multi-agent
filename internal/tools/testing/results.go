package testing

import (
	"bufio"
	"encoding/json"
	"encoding/xml"
	"os"
	"path/filepath"
	"sort"
	"strconv"
	"strings"
	"time"

	"multi_agent/internal/tools"
	"multi_agent/internal/tools/build"
)

// testOutcome is the result of one test.
type testOutcome struct {
	name    string // "com.shop.OrderServiceTest#placesOrder", or "order/TestPlace" for Go
	class   string // "com.shop.OrderServiceTest", or the package "shop/order" for Go
	status  string // "passed", "failed", "error", "skipped"
	message string // why it failed: the assertion message and the start of the stack trace
	full    string // why it failed, whole: the stack trace to its end, for the evaluation
}

// maxFailureLines keeps a failure's message short: the assertion and the
// top of the stack trace say where it went wrong.
const maxFailureLines = 12

// --- JUnit XML (Maven Surefire, Gradle) ------------------------------------------

type junitSuite struct {
	Cases []struct {
		Name      string        `xml:"name,attr"`
		Class     string        `xml:"classname,attr"`
		Failure   *junitProblem `xml:"failure"`
		Error     *junitProblem `xml:"error"`
		Skipped   *struct{}     `xml:"skipped"`
		SystemOut string        `xml:"system-out"`
	} `xml:"testcase"`
}

type junitProblem struct {
	Message string `xml:"message,attr"`
	Type    string `xml:"type,attr"`
	Text    string `xml:",chardata"`
}

// junitOutcomes reads the JUnit reports written since a moment: the ones
// of this run, not older ones still lying in the report folder.
func junitOutcomes(root string, folders []string, since time.Time) []testOutcome {
	var outcomes []testOutcome
	for _, folder := range folders {
		files, _ := filepath.Glob(filepath.Join(root, filepath.FromSlash(folder), "TEST-*.xml"))
		sort.Strings(files)
		for _, file := range files {
			info, err := os.Stat(file)
			if err != nil || info.ModTime().Before(since) {
				continue
			}
			content, err := os.ReadFile(file)
			if err != nil {
				continue
			}
			var suite junitSuite
			if xml.Unmarshal(content, &suite) != nil {
				continue
			}
			for _, test := range suite.Cases {
				outcome := testOutcome{name: test.Class + "#" + test.Name, class: test.Class, status: "passed"}
				switch {
				case test.Failure != nil:
					outcome.status = "failed"
					outcome.message, outcome.full = problemText(test.Failure), wholeProblemText(test.Failure)
				case test.Error != nil:
					outcome.status = "error"
					outcome.message, outcome.full = problemText(test.Error), wholeProblemText(test.Error)
				case test.Skipped != nil:
					outcome.status = "skipped"
				}
				outcomes = append(outcomes, outcome)
			}
		}
	}
	return outcomes
}

// removeReports deletes the JUnit reports of earlier runs.
func removeReports(root string, folders []string) {
	for _, folder := range folders {
		files, _ := filepath.Glob(filepath.Join(root, filepath.FromSlash(folder), "TEST-*.xml"))
		for _, file := range files {
			os.Remove(file)
		}
	}
}

// problemText is the start of a failure: the stack trace begins with the
// exception and its message.
func problemText(problem *junitProblem) string {
	return firstLines(wholeProblemText(problem), maxFailureLines)
}

// wholeProblemText is the failure to its end: the stack trace, or the
// exception and its message when the report has no trace.
func wholeProblemText(problem *junitProblem) string {
	text := strings.TrimSpace(problem.Text)
	if text == "" {
		text = strings.TrimSpace(problem.Type + ": " + problem.Message)
	}
	return build.WithoutColors(text)
}

// --- go test -json ---------------------------------------------------------------

// goTestEvent is one line of "go test -json".
type goTestEvent struct {
	Action  string
	Package string
	Test    string
	Output  string
}

// goTestOutcomes reads the events of "go test -json". A test's output is
// kept only when it failed.
func goTestOutcomes(output string) []testOutcome {
	var outcomes []testOutcome
	printed := map[string]*strings.Builder{}
	scanner := bufio.NewScanner(strings.NewReader(output))
	scanner.Buffer(make([]byte, 1<<20), 1<<20)
	for scanner.Scan() {
		var event goTestEvent
		if json.Unmarshal(scanner.Bytes(), &event) != nil || event.Test == "" {
			continue
		}
		name := event.Package + "/" + event.Test
		switch event.Action {
		case "output":
			if printed[name] == nil {
				printed[name] = &strings.Builder{}
			}
			printed[name].WriteString(event.Output)
		case "pass", "fail", "skip":
			status := map[string]string{"pass": "passed", "fail": "failed", "skip": "skipped"}[event.Action]
			outcome := testOutcome{name: name, class: event.Package, status: status}
			if status == "failed" && printed[name] != nil {
				outcome.full = withoutRunLines(printed[name].String())
				outcome.message = firstLines(outcome.full, maxFailureLines)
			}
			outcomes = append(outcomes, outcome)
		}
	}
	return outcomes
}

// withoutRunLines drops the "=== RUN" and "--- FAIL" lines go test prints
// around a test's own output.
func withoutRunLines(text string) string {
	var kept []string
	for _, line := range tools.SplitLines(text) {
		trimmed := strings.TrimSpace(line)
		if strings.HasPrefix(trimmed, "=== ") || strings.HasPrefix(trimmed, "--- ") {
			continue
		}
		kept = append(kept, line)
	}
	return strings.TrimSpace(strings.Join(kept, "\n"))
}

// firstLines keeps the first n lines of a text and says how many were left out.
func firstLines(text string, n int) string {
	text = build.WithoutColors(text)
	lines := tools.SplitLines(text)
	if len(lines) <= n {
		return text
	}
	return strings.Join(lines[:n], "\n") + "\n\t... " + strconv.Itoa(len(lines)-n) + " more lines"
}

// goTestText is the plain text of "go test -json": what the compiler and
// the tests printed, for finding compiler errors in it.
func goTestText(output string) string {
	var text strings.Builder
	for _, line := range tools.SplitLines(output) {
		var event goTestEvent
		if json.Unmarshal([]byte(line), &event) != nil {
			text.WriteString(line + "\n") // not an event: printed by go itself
			continue
		}
		text.WriteString(event.Output)
	}
	return text.String()
}
