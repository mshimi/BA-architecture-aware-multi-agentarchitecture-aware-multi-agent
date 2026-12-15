package testing

import (
	"fmt"
	"io/fs"
	"path/filepath"
	"strings"

	"multi_agent/internal/tools"
)

// The guards of a test run come with the call (tools.CallInfo): the agent
// loop decides from the role which apply, this package only applies them.
// G2 (OnlyPlannedTests): only the plan's tests and the architecture tests.
// G10 (MaxTestRuns): only named test classes that exist, and at most that
// many runs in one attempt of a task (in the 2026-10-09 runs one worker
// called run_tests 24 times).

// guard applies the guards the call asks for to the tests it names. It
// returns the selectors to run (a planned class named by its simple name
// is given its full name, so that a stale twin in another package does not
// run), or the message that refuses the call. testClasses are the simple
// names of the project's test classes; nil skips that check (Go projects).
func guard(info tools.CallInfo, selectors []string, testClasses map[string]bool) ([]string, string) {
	switch {
	case info.OnlyPlannedTests:
		return plannedGuard(info, selectors)
	case info.MaxTestRuns > 0:
		return namedGuard(selectors, testClasses)
	}
	return selectors, ""
}

// plannedGuard is G2.
func plannedGuard(info tools.CallInfo, selectors []string) ([]string, string) {
	planned := plannedList(info)
	if len(selectors) == 0 {
		return nil, "name the test classes of the plan: " + planned
	}
	var run []string
	for _, selector := range selectors {
		if strings.Contains(selector, "*") || strings.Contains(selector, "..") {
			return nil, "no wildcards or packages; the plan's tests are: " + planned
		}
		class, method, hasMethod := strings.Cut(selector, "#")
		full, message := plannedClass(class, info)
		if message != "" {
			return nil, message
		}
		if hasMethod {
			full += "#" + method
		}
		run = append(run, full)
	}
	return run, ""
}

// plannedClass finds a class the caller asked for among the plan's tests:
// by its full name, by its simple name when exactly one planned class has
// it, or as one of the architecture tests (by its simple name).
func plannedClass(class string, info tools.CallInfo) (string, string) {
	for _, test := range info.ArchitectureTests {
		if class == test || simpleName(class) == test {
			return class, ""
		}
	}
	var matches []string
	for _, test := range info.ExpectedTests {
		test, _, _ = strings.Cut(test, "#")
		if class == test {
			return test, ""
		}
		if !strings.Contains(class, ".") && simpleName(test) == class {
			matches = append(matches, test)
		}
	}
	switch len(matches) {
	case 1:
		return matches[0], ""
	case 0:
		return "", "this test is not in the plan: " + class + "; the plan's tests are: " + plannedList(info)
	}
	return "", fmt.Sprintf("%s is not one class in the plan: %s; give the full name", class, strings.Join(matches, ", "))
}

// plannedList names the plan's tests for a message: "a, b, and ModularityTests".
func plannedList(info tools.CallInfo) string {
	names := append([]string(nil), info.ExpectedTests...)
	names = append(names, info.ArchitectureTests...)
	switch len(names) {
	case 0:
		return "none (the plan names no tests)"
	case 1:
		return names[0]
	}
	return strings.Join(names[:len(names)-1], ", ") + ", and " + names[len(names)-1]
}

// namedGuard is the first part of G10: named classes only; the count is
// countRun's.
func namedGuard(selectors []string, testClasses map[string]bool) ([]string, string) {
	if len(selectors) == 0 {
		return nil, "name the test classes that reach your change; running the whole suite is the evaluation's job"
	}
	for _, selector := range selectors {
		if strings.Contains(selector, "*") || strings.Contains(selector, "..") {
			return nil, "no wildcards or packages; name the test classes"
		}
		class, _, _ := strings.Cut(selector, "#")
		if testClasses != nil && !testClasses[simpleName(class)] {
			return nil, fmt.Sprintf("there is no test class %s under src/test", class)
		}
	}
	return selectors, ""
}

// countRun is the second part of G10: it counts a test run and refuses the
// one after the caller's limit. A run of the architecture tests alone is
// not counted: a role that changes code is to check the module rules after
// every change, and that check takes seconds, not minutes.
func countRun(info tools.CallInfo, selectors []string) string {
	if info.MaxTestRuns <= 0 || info.Counter == nil || onlyArchitectureTests(selectors, info.ArchitectureTests) {
		return ""
	}
	if info.Counter.Add("run_tests") > info.MaxTestRuns {
		return fmt.Sprintf("limit reached: you ran the tests %d times in this task; hand in your result", info.MaxTestRuns)
	}
	return ""
}

func onlyArchitectureTests(selectors, architectureTests []string) bool {
	if len(selectors) == 0 {
		return false
	}
	for _, selector := range selectors {
		class, _, _ := strings.Cut(selector, "#")
		found := false
		for _, test := range architectureTests {
			if class == test || simpleName(class) == test {
				found = true
			}
		}
		if !found {
			return false
		}
	}
	return true
}

// testClassNames are the simple names of the test classes of a Java or
// Kotlin project: the files below a src/test folder.
func testClassNames(workspace *tools.Workspace) map[string]bool {
	names := map[string]bool{}
	root := workspace.Root()
	filepath.WalkDir(root, func(path string, entry fs.DirEntry, err error) error {
		if err != nil {
			return nil
		}
		if entry.IsDir() {
			if path != root && tools.SkippedFolder(entry.Name()) {
				return filepath.SkipDir
			}
			return nil
		}
		relative := "/" + workspace.Relative(path)
		extension := filepath.Ext(entry.Name())
		if strings.Contains(relative, "/src/test/") && (extension == ".java" || extension == ".kt") {
			names[strings.TrimSuffix(entry.Name(), extension)] = true
		}
		return nil
	})
	return names
}
