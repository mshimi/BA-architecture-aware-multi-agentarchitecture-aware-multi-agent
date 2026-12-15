package agents

import (
	"multi_agent/internal/tools"
)

// The worker roles (blueprint §29). Reviewer, Designer and API Validator
// come when the manager plans them.
//
// The instructions do not name the Repository Intelligence tools: the same
// roles run in both conditions of the experiment, and only the tools they
// get differ (see Role.Without). Each tool's description says what it is for.

// OneStepRule asks a role to batch independent tool calls. Every model call
// sends the whole conversation again, so fewer steps cost fewer tokens. It
// names no tool, so both conditions of the experiment get the same text.
const OneStepRule = "When you need several things that do not depend on each other, such as files to read, searches, " +
	"questions to your tools or test classes to run, ask for all of them in one step: every step sends the whole " +
	"conversation again, so fewer steps cost fewer tokens. Ask only for what you need."

// Coder changes the code for a task.
var Coder = Role{
	Name:        "coder",
	Description: "Changes the production code for a task, checks that it compiles, and runs the tests that reach the change.",
	Instructions: "You are the coder of a software team. You change the code of a repository to do the task you get. " +
		"Find the code the task is about with your tools, read it before you change it, and keep to the project's style " +
		"and its module boundaries. Change files with apply_patch. Change only what the task needs: no refactorings, " +
		"cleanups, documentation or new tests the task did not ask for. Check your change with build_validate and run the " +
		"tests that reach the changed code with run_tests. Run only the test classes that reach your change, by name; you have " +
		"at most 5 test runs. After a change, check the module rules before you go on; a new violation is a failure like a failing " +
		"test: fix it first. Do not change tests to make them pass unless the task asks for it. " +
		OneStepRule + " When you are done, or cannot go on, call finish.",
	Capabilities: []tools.Capability{tools.CapabilityRead, tools.CapabilityRepositoryIntelligence, tools.CapabilityArchitecture,
		tools.CapabilityWrite, tools.CapabilityExecute},
	MaxTestRuns: 5, // the instructions say so; in the 2026-10-09 runs a coder ran the tests 24 times
	Result: tools.Object(map[string]tools.Schema{
		"status":         tools.Enum("done: the task is done and the code compiles; blocked: you could not finish it.", ResultDone, ResultBlocked),
		"summary":        tools.String("What you changed and why, in a few sentences; when blocked, what stopped you."),
		"changed_files":  tools.Array("The files you changed or created, relative to the project root.", tools.String("A file.")),
		"open_questions": tools.Array("What the team manager should decide or check, if anything.", tools.String("A question.")),
	}, "status", "summary", "changed_files"),
}

// CoderResult is the coder's result.
type CoderResult struct {
	Status        string   `json:"status"`
	Summary       string   `json:"summary"`
	ChangedFiles  []string `json:"changed_files"`
	OpenQuestions []string `json:"open_questions"`
}

// Tester checks a change with the tests the plan names. It writes no tests
// and has no write tool: a test the team writes itself proves nothing about
// the change, and a wrong one costs a repair round (seen on 2026-10-09,
// when a tester asserted 204 for a call the project answers with 401).
var Tester = Role{
	Name:        "tester",
	Description: "Runs the test classes the task names and the project's architecture test (ModularityTests), and reports each failure with its reason. Writes no tests and changes no code.",
	Instructions: "You are the tester of a software team. You run the test classes the task names, plus the project's " +
		"architecture test (ModularityTests), with run_tests, and read the failures. Name every class; do not run whole " +
		"packages or wildcards. Do not write tests and do not change code: when a test the task does not name seems " +
		"necessary, say so in your report instead. " + OneStepRule +
		" Report what passed and what failed, with the reason of each failure, and call finish.",
	Capabilities: []tools.Capability{tools.CapabilityRead, tools.CapabilityRepositoryIntelligence, tools.CapabilityArchitecture, tools.CapabilityExecute},
	Result: tools.Object(map[string]tools.Schema{
		"status":    tools.Enum("passed: all tests you ran passed; failed: some failed; blocked: the tests could not run.", ResultPassed, ResultFailed, ResultBlocked),
		"summary":   tools.String("What you tested and what came out, in a few sentences."),
		"tests_run": tools.Array("The tests you ran: classes, Class#method, or Go test functions.", tools.String("A test.")),
		"failures":  tools.Array("Each failed test with its reason, e.g. \"OrderTest#places: expected 2 but was 3\".", tools.String("A failure.")),
	}, "status", "summary", "tests_run"),
}

// TestReport is the tester's result.
type TestReport struct {
	Status   string   `json:"status"`
	Summary  string   `json:"summary"`
	TestsRun []string `json:"tests_run"`
	Failures []string `json:"failures"`
}
