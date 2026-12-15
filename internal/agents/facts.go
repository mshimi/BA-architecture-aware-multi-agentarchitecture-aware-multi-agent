package agents

import (
	"fmt"
	"strings"
)

// The roles a file has in a task.
const (
	FileEdit   = "edit"
	FileNew    = "new"
	FileDelete = "delete"
	FileMove   = "move"
)

// FileFact is one file of a task: its path relative to the project root,
// what the task does with it, and for a move where it goes.
type FileFact struct {
	Path string `json:"path"`
	Role string `json:"role"`
	To   string `json:"to,omitempty"`
}

// Facts is what the manager found for a task, as data the worker can act
// on (Table 7.1 of the book: the inputs of a typed delegation).
type Facts struct {
	Files           []FileFact `json:"files"`
	Callers         []string   `json:"callers"`
	NamedInterfaces []string   `json:"named_interfaces"`
	TestsReaching   []string   `json:"tests_reaching"`
}

// ExpectedOutput is what must be true when the task is done.
type ExpectedOutput struct {
	Tests           []string `json:"tests"`            // fully qualified test classes
	ModularityTests bool     `json:"modularity_tests"` // the project's architecture test is required
}

// factsText renders a task's facts and expected output for its first
// message. It says that the list is where to start, not a fence: in the
// baseline the list will sometimes be incomplete, and the coder must be
// able to recover from that in both conditions.
func factsText(task Task) string {
	var text strings.Builder
	facts := task.Facts
	if len(facts.Files) > 0 {
		text.WriteString("Files of this task (from the plan; start with these):\n")
		for _, file := range facts.Files {
			line := fmt.Sprintf("- %-6s  %s", file.Role, file.Path)
			if file.To != "" {
				line += " -> " + file.To
			}
			text.WriteString(line + "\n")
		}
	}
	if len(facts.Callers) > 0 {
		text.WriteString("Callers: " + strings.Join(facts.Callers, "; ") + "\n")
	}
	if len(facts.NamedInterfaces) > 0 {
		text.WriteString("Named interfaces: " + strings.Join(facts.NamedInterfaces, ", ") + "\n")
	}
	if len(facts.TestsReaching) > 0 {
		text.WriteString("Tests that reach this code: " + strings.Join(facts.TestsReaching, ", ") + "\n")
	}
	if len(facts.Files) > 0 {
		text.WriteString("If the build or a test shows a file the list is missing, find it with search and name it in your report.\n")
	}

	tests := task.ExpectedOutput.Tests
	architecture := ""
	if task.ExpectedOutput.ModularityTests {
		architecture = "the project's architecture tests"
		if len(task.ArchitectureTests) > 0 {
			architecture = strings.Join(task.ArchitectureTests, ", ")
		}
	}
	if task.Role.runsTestsOnly() {
		switch {
		case len(tests) > 0 && architecture != "":
			text.WriteString("Run exactly these test classes plus " + architecture + ": " + strings.Join(tests, ", ") + "\n")
		case len(tests) > 0:
			text.WriteString("Run exactly these test classes: " + strings.Join(tests, ", ") + "\n")
		case architecture != "":
			text.WriteString("Run exactly these test classes: " + architecture + "\n")
		}
		return text.String()
	}
	switch {
	case len(tests) > 0 && architecture != "":
		text.WriteString("When you are done, these tests must pass: " + strings.Join(tests, ", ") + ", and " + architecture + ".\n")
	case len(tests) > 0:
		text.WriteString("When you are done, these tests must pass: " + strings.Join(tests, ", ") + ".\n")
	case architecture != "":
		text.WriteString("When you are done, these tests must pass: " + architecture + ".\n")
	}
	return text.String()
}
