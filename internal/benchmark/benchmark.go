// Package benchmark holds the refactoring tasks of the experiment and
// prepares them (blueprint §3: benchmark/tasks, benchmark/runner).
//
// A task set is a folder with project.json (the project and the commit the
// tasks start from, and optionally a baseline patch: a fix the pinned commit
// needs so that its own tests are green, committed before every task) and one
// folder per task with:
//
//	task.json       the task: ID, category, the text the team gets, files
//	setup.patch     changes before the task starts, e.g. the architecture
//	                violation to repair (optional)
//	solution.patch  the reference solution, which proves the task can be done
//	hidden/         tests copied into the project only after the team is
//	                done, so the agents never see them; their paths are the
//	                project's (hidden/src/test/java/...)
//	wrong/          wrong solutions (optional): patches the hidden tests must
//	                catch, which proves the tests can tell right from wrong
//
// The hidden tests are of two kinds:
//
//	goal tests   check that the task is done; they fail on the project
//	             before the change
//	guard tests  check that nothing else changed (behavior, architecture);
//	             they pass before and after. They compare with golden files
//	             that the original program wrote (see Record).
package benchmark

import (
	"context"
	"encoding/json"
	"fmt"
	"io/fs"
	"os"
	"os/exec"
	"path/filepath"
	"sort"
	"strings"
)

// Project is the project a task set runs on.
type Project struct {
	Name       string `json:"name"`
	Repository string `json:"repository"` // where to clone it from
	Commit     string `json:"commit"`     // the state every task starts from
	Build      string `json:"build"`      // e.g. "maven"
	JDK        string `json:"jdk"`

	// BaselinePatch is a patch the pinned commit needs so that the project's
	// own tests pass (optional). Prepare commits it before the task's setup,
	// so every task starts from a green project and the patch is not part of
	// what the team changes.
	BaselinePatch string `json:"baseline_patch,omitempty"`

	Folder string `json:"-"` // where project.json is
}

// Task is one refactoring task.
type Task struct {
	ID           string `json:"id"`
	Category     string `json:"category"`      // A to F, see the task set's README
	CategoryName string `json:"category_name"` // e.g. "architecture violation"
	Title        string `json:"title"`
	Task         string `json:"task"` // what the team gets, word for word: the precise text, naming classes and packages

	// TaskTicket is the same task as a user would write it in a ticket: the
	// reason and the goal, without class or package names (optional). A run
	// gets either text; the hidden tests are the same for both.
	TaskTicket string `json:"task_ticket,omitempty"`
	SetupPatch string `json:"setup_patch,omitempty"`

	// SetupBreaksBuild says that the setup leaves the project in a state
	// that does not compile, e.g. a refactoring left half done (N1). The
	// guard tests cannot run there, so they are recorded and checked on the
	// project without the setup (PrepareBase).
	SetupBreaksBuild bool `json:"setup_breaks_build,omitempty"`

	// GoldenOnOriginal records the guard tests' golden files on the project
	// without the setup, like SetupBreaksBuild, although the setup compiles:
	// for a repair whose seed keeps the behaviour and changes the structure
	// only (the Z family), the original program is still the reference.
	GoldenOnOriginal bool     `json:"golden_on_original,omitempty"`
	SolutionPatch    string   `json:"solution_patch"`
	HiddenTests      string   `json:"hidden_tests"`   // folder, relative to the task's folder
	ExpectedFiles    []string `json:"expected_files"` // the files the reference solution changes

	// GuardTests are the hidden test classes that must pass before and
	// after the change; all other hidden tests are goal tests.
	GuardTests []string `json:"guard_tests,omitempty"`

	// WrongSolutions is a folder of patches the hidden tests must catch.
	WrongSolutions string `json:"wrong_solutions,omitempty"`

	// The fields below belong to tasks with property-based hidden tests
	// (the Z family): one hidden test method per property, named p1_… to
	// p6_…, and an evaluation that says which property a run lost.

	// Properties are the properties this task checks, e.g. P1, P3, P4, P5,
	// P6; a property not listed is not applicable (Z2 has no P5).
	Properties []string `json:"properties,omitempty"`

	// Flaky are the test methods ("Class#method", simple class name) that
	// failed in one of three runs on the original program: a failure of one
	// of them is never counted against the team without a look by hand.
	Flaky []string `json:"flaky,omitempty"`

	// WrongSolutionsCaughtBy names, per wrong solution (the patch's name
	// without .patch), the hidden test methods that must catch it, as
	// "Class#method"; one of them is enough.
	WrongSolutionsCaughtBy map[string][]string `json:"wrong_solutions_caught_by,omitempty"`

	// Alternatives is a folder of patches with other correct repairs; every
	// one must pass the hidden tests and the project's suite.
	Alternatives string `json:"alternatives,omitempty"`

	// Diagnostic is a folder with one test class at the project's paths
	// that observes, without judging, where the figures come from (R2); it
	// runs on its own after the hidden tests and never fails a run.
	// DiagnosticTest is its class, DiagnosticPatches a folder of patches
	// whose observations verify compares with DiagnosticExpected.
	Diagnostic         string                           `json:"diagnostic,omitempty"`
	DiagnosticTest     string                           `json:"diagnostic_test,omitempty"`
	DiagnosticPatches  string                           `json:"diagnostic_patches,omitempty"`
	DiagnosticExpected map[string]DiagnosticExpectation `json:"diagnostic_expected,omitempty"`

	Folder string `json:"-"` // where task.json is
}

// Load reads a task set: the project and its tasks, sorted by ID.
func Load(folder string) (Project, []Task, error) {
	var project Project
	if err := readJSON(filepath.Join(folder, "project.json"), &project); err != nil {
		return project, nil, err
	}
	project.Folder = folder
	entries, err := os.ReadDir(folder)
	if err != nil {
		return project, nil, err
	}
	var tasks []Task
	for _, entry := range entries {
		if !entry.IsDir() {
			continue
		}
		if _, err := os.Stat(filepath.Join(folder, entry.Name(), "task.json")); err != nil {
			continue
		}
		task, err := LoadTask(filepath.Join(folder, entry.Name()))
		if err != nil {
			return project, nil, err
		}
		tasks = append(tasks, task)
	}
	sort.Slice(tasks, func(i, j int) bool { return tasks[i].ID < tasks[j].ID })
	return project, tasks, nil
}

// Find returns the task with the ID.
func Find(tasks []Task, id string) (Task, error) {
	for _, task := range tasks {
		if task.ID == id {
			return task, nil
		}
	}
	return Task{}, fmt.Errorf("there is no task %s", id)
}

// Prepare makes the project folder dest for a task: a clone of source at the
// project's commit, with the project's baseline patch and the task's setup
// applied and committed, and then the history replaced by the one commit
// "project". The commit keeps both out of what the team changes (git diff
// shows only the team's work), and the single commit keeps the setup out
// of what the team can read (git log and git show would show the repair).
func Prepare(ctx context.Context, project Project, task Task, source, dest string) error {
	if err := PrepareBase(ctx, project, source, dest); err != nil {
		return err
	}
	if task.SetupPatch != "" {
		if err := commitPatch(ctx, dest, filepath.Join(task.Folder, task.SetupPatch), "benchmark setup "+task.ID); err != nil {
			return err
		}
	}
	return resetHistory(ctx, dest)
}

// PrepareBase makes the project folder dest without any task's setup: the
// project at its commit with the baseline patch committed. It is the
// original program the golden files of a task whose setup breaks the build
// are recorded on.
//
// source is either a snapshot (a folder without .git that already holds the
// project at its commit, e.g. test-projects/notjusttours), which is copied,
// or a clone with the project's history, which is cloned and checked out at
// the commit.
func PrepareBase(ctx context.Context, project Project, source, dest string) error {
	if _, err := os.Stat(dest); err == nil {
		return fmt.Errorf("%s exists already; give a new folder", dest)
	}
	if isSnapshot(source) {
		if err := copySnapshot(ctx, source, dest); err != nil {
			return err
		}
	} else {
		// The files keep the repository's line endings (LF), also on Windows with
		// core.autocrlf: formatters like Spotless check new files (from patches,
		// tests or the agents) against the endings of the checkout.
		if err := run(ctx, "", "git", "clone", "--quiet", "--config", "core.autocrlf=false", "--config", "core.eol=lf", source, dest); err != nil {
			return err
		}
		if err := run(ctx, dest, "git", "checkout", "--quiet", project.Commit); err != nil {
			return err
		}
	}
	if project.BaselinePatch != "" {
		return commitPatch(ctx, dest, filepath.Join(project.Folder, project.BaselinePatch), "benchmark baseline")
	}
	return nil
}

// commitPatch applies a patch to the project and commits it.
func commitPatch(ctx context.Context, dest, patch, message string) error {
	if err := applyPatch(ctx, dest, patch); err != nil {
		return err
	}
	if err := run(ctx, dest, "git", "add", "--all"); err != nil {
		return err
	}
	return run(ctx, dest, "git", "-c", "user.name=benchmark", "-c", "user.email=benchmark@local",
		"commit", "--quiet", "-m", message)
}

// ApplySolution applies the task's reference solution to a prepared project.
func ApplySolution(ctx context.Context, task Task, dest string) error {
	return applyPatch(ctx, dest, filepath.Join(task.Folder, task.SolutionPatch))
}

// CopyHiddenTests copies the task's hidden tests into the project and returns
// their test class names, e.g. "BenchmarkA1Tests".
func CopyHiddenTests(task Task, dest string) ([]string, error) {
	return CopyTests(filepath.Join(task.Folder, task.HiddenTests), dest)
}

// CopyTests copies the files below folder into the project, at the same
// paths, and returns the names of the test classes among them.
func CopyTests(folder, dest string) ([]string, error) {
	var classes []string
	err := filepath.WalkDir(folder, func(path string, entry fs.DirEntry, err error) error {
		if err != nil || entry.IsDir() {
			return err
		}
		relative, err := filepath.Rel(folder, path)
		if err != nil {
			return err
		}
		content, err := os.ReadFile(path)
		if err != nil {
			return err
		}
		target := filepath.Join(dest, relative)
		if err := os.MkdirAll(filepath.Dir(target), 0o755); err != nil {
			return err
		}
		if err := os.WriteFile(target, content, 0o644); err != nil {
			return err
		}
		if name := filepath.Base(path); strings.HasSuffix(name, "Tests.java") || strings.HasSuffix(name, "Test.java") {
			classes = append(classes, strings.TrimSuffix(name, ".java"))
		}
		return nil
	})
	sort.Strings(classes)
	return classes, err
}

// GoalTests returns the hidden test classes that are not guard tests.
func GoalTests(task Task, hidden []string) []string {
	var goals []string
	for _, class := range hidden {
		isGuard := false
		for _, guard := range task.GuardTests {
			if class == guard {
				isGuard = true
			}
		}
		if !isGuard {
			goals = append(goals, class)
		}
	}
	return goals
}

// WrongSolutions returns the paths of the task's wrong solutions, sorted.
func WrongSolutions(task Task) ([]string, error) {
	if task.WrongSolutions == "" {
		return nil, nil
	}
	patches, err := filepath.Glob(filepath.Join(task.Folder, task.WrongSolutions, "*.patch"))
	sort.Strings(patches)
	return patches, err
}

// ApplyPatch applies a patch, e.g. a wrong solution, to a prepared project.
func ApplyPatch(ctx context.Context, dest, patch string) error {
	return applyPatch(ctx, dest, patch)
}

// RecordVariable is the environment variable that makes the guard tests
// write their golden files instead of comparing with them.
const RecordVariable = "BENCHMARK_RECORD"

// SaveGolden copies the golden files that the guard tests wrote in a
// prepared project (src/test/resources/benchmark/<task>/) into the task's
// hidden tests, and returns their names.
func SaveGolden(task Task, dest string) ([]string, error) {
	relative := filepath.Join("src", "test", "resources", "benchmark", task.ID)
	files, err := filepath.Glob(filepath.Join(dest, relative, "*.json"))
	if err != nil {
		return nil, err
	}
	if len(files) == 0 {
		return nil, fmt.Errorf("the guard tests wrote no golden file into %s", filepath.Join(dest, relative))
	}
	target := filepath.Join(task.Folder, task.HiddenTests, relative)
	if err := os.MkdirAll(target, 0o755); err != nil {
		return nil, err
	}
	var names []string
	for _, file := range files {
		content, err := os.ReadFile(file)
		if err != nil {
			return nil, err
		}
		if err := os.WriteFile(filepath.Join(target, filepath.Base(file)), content, 0o644); err != nil {
			return nil, err
		}
		names = append(names, filepath.Base(file))
	}
	sort.Strings(names)
	return names, nil
}

func applyPatch(ctx context.Context, dest, patch string) error {
	absolute, err := filepath.Abs(patch)
	if err != nil {
		return err
	}
	return run(ctx, dest, "git", "apply", "--whitespace=nowarn", absolute)
}

func run(ctx context.Context, dir, name string, args ...string) error {
	command := exec.CommandContext(ctx, name, args...)
	command.Dir = dir
	if output, err := command.CombinedOutput(); err != nil {
		return fmt.Errorf("%s %s: %v\n%s", name, strings.Join(args, " "), err, output)
	}
	return nil
}

func readJSON(path string, target any) error {
	content, err := os.ReadFile(path)
	if err != nil {
		return err
	}
	if err := json.Unmarshal(content, target); err != nil {
		return fmt.Errorf("%s: %w", path, err)
	}
	return nil
}
