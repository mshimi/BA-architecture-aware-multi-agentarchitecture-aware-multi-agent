package manager

import (
	"encoding/json"
	"fmt"
	"path/filepath"
	"regexp"
	"sort"
	"strings"

	"multi_agent/internal/agents"
	"multi_agent/internal/orchestration"
	"multi_agent/internal/tools"
)

// planSchema is the schema of the plan the manager hands in with finish.
// The roles it may give tasks to are an enum, so the model sees them.
func planSchema(workerRoles []string) tools.Schema {
	sort.Strings(workerRoles)
	file := tools.Object(map[string]tools.Schema{
		"path": tools.String("A file, relative to the project root: one plain path, no comments."),
		"role": tools.Enum("What the task does with the file.", agents.FileEdit, agents.FileNew, agents.FileDelete, agents.FileMove),
		"to":   tools.String("For move only: the new path, relative to the project root."),
	}, "path", "role")
	facts := tools.Object(map[string]tools.Schema{
		"files":            tools.Array("Every file the task edits, creates, deletes or moves.", file),
		"callers":          tools.Array("The callers of the changed code you found, e.g. \"com.shop.web.OrderController -> com.shop.OrderService\".", tools.String("A caller.")),
		"named_interfaces": tools.Array("The named interfaces (exposed packages) the change uses or must keep.", tools.String("A named interface.")),
		"tests_reaching":   tools.Array("The existing test classes that reach this code, fully qualified, e.g. com.shop.OrderServiceTest.", tools.String("A test class.")),
	}, "files", "callers", "named_interfaces", "tests_reaching")
	expected := tools.Object(map[string]tools.Schema{
		"tests":            tools.Array("The test classes that must pass when the task is done, fully qualified, named as they exist after the change (a moved test in its new package).", tools.String("A test class.")),
		"modularity_tests": tools.Boolean("Whether the project's architecture test must pass; always true when a class moves between modules."),
	}, "tests", "modularity_tests")
	task := tools.Object(map[string]tools.Schema{
		"id":              tools.String("A short ID, e.g. \"T1\"."),
		"role":            tools.Enum("The worker role that does the task.", workerRoles...),
		"goal":            tools.String("What the worker should do, clear enough to do it without asking: what to change, where, and what must stay as it is."),
		"context":         tools.String("Why: the reasons and constraints the worker needs, such as what must stay as it is, traps you found and decisions you took. The files and tests go into facts and expected_output, not here. Optional."),
		"depends_on":      tools.Array("The IDs of the tasks that must succeed before this one starts.", tools.String("A task ID.")),
		"facts":           facts,
		"expected_output": expected,
	}, "id", "role", "goal", "facts", "expected_output")
	// The impact lists are at the top level, not one nested object: models
	// wrote the nested object wrongly in the pilot runs. Since v2.0.0 files
	// and tests are optional: the tasks' facts are what counts, and asking
	// for every path twice doubled the plan and let the two disagree.
	return tools.Object(map[string]tools.Schema{
		"interpretation":       tools.String("What the user wants, in your own words, in one or two sentences."),
		"modules":              tools.Array("Impact: the modules the task concerns.", tools.String("A module.")),
		"files":                tools.Array("Impact: the files that will change. Optional; the tasks' facts are what counts.", tools.String("A file path.")),
		"tests":                tools.Array("Impact: the test classes that check the change. Optional; the tasks' expected_output is what counts.", tools.String("A test class.")),
		"tasks":                tools.Array("The tasks for the workers, in order. Empty only when you have unresolved questions.", task),
		"assumptions":          tools.Array("What you assumed where the task left something open.", tools.String("An assumption.")),
		"unresolved_questions": tools.Array("What the user must answer before the work can start; leave empty when you can plan.", tools.String("A question.")),
	}, "interpretation", "modules", "tasks")
}

// checkPlan returns the check of a plan that fits the schema: the tasks
// must make an execution plan the orchestrator can run (known roles,
// dependencies that exist, no cycle), a plan without tasks must say why,
// the tasks' facts must hold (see checkFacts), and with policy.FixedTeam
// the plan has one coder and one tester task (guard G1). The message goes
// back to the manager to correct its plan.
func checkPlan(workerRoles map[string]bool, project Project, architectureTests []string, policy orchestration.Policy) func(result json.RawMessage) string {
	return func(result json.RawMessage) string {
		var plan PlanResponse
		if err := json.Unmarshal(result, &plan); err != nil {
			return err.Error()
		}
		if len(plan.Tasks) == 0 {
			if len(plan.UnresolvedQuestions) == 0 {
				return "plan at least one task, or list in unresolved_questions what the user must answer first"
			}
			return ""
		}
		plan = plan.normalized(architectureTests)
		var problems []string
		if err := plan.executionPlan().Validate(workerRoles); err != nil {
			problems = append(problems, err.Error())
		}
		if policy.FixedTeam {
			if err := plan.executionPlan().CheckTeam(policy.Team()); err != nil {
				problems = append(problems, err.Error())
			}
		}
		problems = append(problems, checkFacts(plan, project, architectureTests)...)
		return strings.Join(problems, "; ")
	}
}

// fullyQualified is a Java test class with its package, optionally with
// one method: com.shop.OrderServiceTest or com.shop.OrderServiceTest#places.
var fullyQualified = regexp.MustCompile(`^([a-z_][A-Za-z0-9_]*\.)+[A-Z][A-Za-z0-9_$]*(#[A-Za-z_][A-Za-z0-9_]*)?$`)

// checkFacts checks the typed part of the tasks, all problems at once:
// a coder task names its files; every path is plain; files to edit,
// delete or move exist and files to create do not, in the project as it
// is now (so a repair plan may edit what the first coder created); test
// names are fully qualified (Java projects); a tester task names its
// tests. Without a project the paths are not looked up.
func checkFacts(plan PlanResponse, project Project, architectureTests []string) []string {
	java := project == nil || project.Java()
	var problems []string
	for _, task := range plan.Tasks {
		if task.Role == agents.Coder.Name && len(task.Facts.Files) == 0 {
			problems = append(problems, task.ID+": list the files the coder will change in facts.files")
		}
		for i, file := range task.Facts.Files {
			where := fmt.Sprintf("%s.facts.files[%d]", task.ID, i)
			problems = append(problems, checkFile(where, file, project)...)
		}
		if java {
			for i, test := range task.Facts.TestsReaching {
				if !fullyQualified.MatchString(test) && !agents.IsArchitectureTest(test, architectureTests) {
					problems = append(problems, fmt.Sprintf("%s.facts.tests_reaching[%d] %q: give the fully qualified class name, e.g. com.shop.OrderServiceTest", task.ID, i, test))
				}
			}
			for i, test := range task.ExpectedOutput.Tests {
				if !fullyQualified.MatchString(test) {
					problems = append(problems, fmt.Sprintf("%s.expected_output.tests[%d] %q: give the fully qualified class name, e.g. com.shop.OrderServiceTest", task.ID, i, test))
				}
			}
		}
		if task.Role == agents.Tester.Name && len(task.ExpectedOutput.Tests) == 0 && !task.ExpectedOutput.ModularityTests {
			problems = append(problems, task.ID+": name the tests the tester runs in expected_output.tests")
		}
	}
	return problems
}

// checkFile checks one file of a task's facts. Without a project only the
// form is checked, not whether the files exist.
func checkFile(where string, file agents.FileFact, project Project) []string {
	var problems []string
	if message := plainPath(file.Path); message != "" {
		return append(problems, fmt.Sprintf("%s.path %q %s", where, file.Path, message))
	}
	if file.Role != agents.FileMove && file.To != "" {
		problems = append(problems, where+".to is only for a move")
	}
	if file.Role == agents.FileMove {
		if file.To == "" {
			problems = append(problems, where+".to is missing for a move")
		} else if message := plainPath(file.To); message != "" {
			problems = append(problems, fmt.Sprintf("%s.to %q %s", where, file.To, message))
		}
	}
	if project == nil || len(problems) > 0 {
		return problems
	}

	found, message := project.IsFile(file.Path)
	switch {
	case message != "":
		problems = append(problems, fmt.Sprintf("%s.path %s", where, message))
	case file.Role == agents.FileNew && found:
		problems = append(problems, fmt.Sprintf("%s.path exists already: %s; use role edit", where, file.Path))
	case file.Role != agents.FileNew && !found:
		problems = append(problems, fmt.Sprintf("%s.path does not exist: %s", where, file.Path))
	}
	if file.Role == agents.FileMove {
		found, message := project.IsFile(file.To)
		switch {
		case message != "":
			problems = append(problems, fmt.Sprintf("%s.to %s", where, message))
		case found:
			problems = append(problems, fmt.Sprintf("%s.to exists already: %s", where, file.To))
		}
	}
	return problems
}

// plainPath says what is wrong with a path from the plan, or "": it must
// be one path relative to the project root, without comments.
func plainPath(path string) string {
	switch {
	case path == "":
		return "is empty; give a path relative to the project root"
	case strings.Contains(path, ","):
		// "A.java, B.java": two paths in one entry. The existence check would
		// say "no file A.java, B.java", which does not say what to do.
		return "holds more than one path; give one path per entry"
	case strings.ContainsAny(path, " \t\n(") || filepath.IsAbs(path) || strings.HasPrefix(path, "/") || filepath.VolumeName(path) != "":
		return "is not a plain path; give one path relative to the project root"
	}
	return ""
}

// normalizedPath is a path of the plan in the tools' form: "/" separators,
// no leading "./", no surrounding whitespace.
func normalizedPath(path string) string {
	path = filepath.ToSlash(strings.TrimSpace(path))
	return strings.TrimPrefix(path, "./")
}

// normalized returns the plan with its facts in one form: paths
// normalized, the project's architecture tests folded from the expected
// tests into modularity_tests, and the plan-level files and tests derived
// from the tasks when the manager left them out.
func (p PlanResponse) normalized(architectureTests []string) PlanResponse {
	var tasks []PlannedTask
	for _, task := range p.Tasks {
		var files []agents.FileFact
		for _, file := range task.Facts.Files {
			file.Path = normalizedPath(file.Path)
			if file.To != "" {
				file.To = normalizedPath(file.To)
			}
			files = append(files, file)
		}
		task.Facts.Files = files
		var tests []string
		for _, test := range task.ExpectedOutput.Tests {
			if agents.IsArchitectureTest(test, architectureTests) {
				task.ExpectedOutput.ModularityTests = true
				continue
			}
			tests = append(tests, test)
		}
		task.ExpectedOutput.Tests = tests
		tasks = append(tasks, task)
	}
	p.Tasks = tasks

	if len(p.Impact.Files) == 0 {
		for _, task := range p.Tasks {
			for _, file := range task.Facts.Files {
				p.Impact.Files = appendNew(p.Impact.Files, file.Path)
				if file.To != "" {
					p.Impact.Files = appendNew(p.Impact.Files, file.To)
				}
			}
		}
	}
	if len(p.Impact.Tests) == 0 {
		for _, task := range p.Tasks {
			for _, test := range task.ExpectedOutput.Tests {
				p.Impact.Tests = appendNew(p.Impact.Tests, test)
			}
		}
	}
	return p
}

func appendNew(list []string, item string) []string {
	for _, have := range list {
		if have == item {
			return list
		}
	}
	return append(list, item)
}
