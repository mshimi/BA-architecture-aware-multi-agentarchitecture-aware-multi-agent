package benchmark

import (
	"context"
	"os"
	"os/exec"
	"path/filepath"
	"strings"
	"testing"
)

func git(t *testing.T, dir string, args ...string) string {
	t.Helper()
	command := exec.Command("git", args...)
	command.Dir = dir
	command.Env = append(os.Environ(), "GIT_AUTHOR_NAME=t", "GIT_AUTHOR_EMAIL=t@t", "GIT_COMMITTER_NAME=t", "GIT_COMMITTER_EMAIL=t@t")
	output, err := command.CombinedOutput()
	if err != nil {
		t.Fatalf("git %v: %v\n%s", args, err, output)
	}
	return strings.TrimSpace(string(output))
}

func TestPrepareAndSolve(t *testing.T) {
	if _, err := exec.LookPath("git"); err != nil {
		t.Skip("git is not installed")
	}
	// A project with two commits; the tasks start from the first.
	source := t.TempDir()
	git(t, source, "init", "-q")
	os.WriteFile(filepath.Join(source, "Order.java"), []byte("class Order {}\n"), 0o644)
	git(t, source, "add", ".")
	git(t, source, "commit", "-q", "-m", "first")
	commit := git(t, source, "rev-parse", "HEAD")
	os.WriteFile(filepath.Join(source, "Order.java"), []byte("class Order { int later; }\n"), 0o644)
	git(t, source, "commit", "-q", "-am", "second")

	// A task with a setup, a solution and a hidden test.
	folder := t.TempDir()
	os.WriteFile(filepath.Join(folder, "setup.patch"), []byte(`diff --git a/Order.java b/Order.java
--- a/Order.java
+++ b/Order.java
@@ -1 +1 @@
-class Order {}
+class Order { int broken; }
`), 0o644)
	os.WriteFile(filepath.Join(folder, "solution.patch"), []byte(`diff --git a/Order.java b/Order.java
--- a/Order.java
+++ b/Order.java
@@ -1 +1 @@
-class Order { int broken; }
+class Order { int fixed; }
`), 0o644)
	os.MkdirAll(filepath.Join(folder, "hidden", "src", "test"), 0o755)
	os.WriteFile(filepath.Join(folder, "hidden", "src", "test", "BenchmarkZ1Tests.java"), []byte("class BenchmarkZ1Tests {}\n"), 0o644)
	task := Task{ID: "Z1", SetupPatch: "setup.patch", SolutionPatch: "solution.patch", HiddenTests: "hidden", Folder: folder}

	dest := filepath.Join(t.TempDir(), "project")
	if err := Prepare(context.Background(), Project{Commit: commit}, task, source, dest); err != nil {
		t.Fatal(err)
	}
	content, _ := os.ReadFile(filepath.Join(dest, "Order.java"))
	if string(content) != "class Order { int broken; }\n" {
		t.Errorf("after the setup: %q", content)
	}
	// The setup is committed: the team's changes are all git shows.
	if status := git(t, dest, "status", "--porcelain"); status != "" {
		t.Errorf("the setup must be committed: %q", status)
	}
	// And the history is one commit without the setup's name or a remote:
	// git log and git show must not reveal the repair.
	if count := git(t, dest, "rev-list", "--count", "HEAD"); count != "1" {
		t.Errorf("the history has %s commits, want 1", count)
	}
	if subject := git(t, dest, "log", "-1", "--format=%s"); subject != "project" {
		t.Errorf("the one commit is %q, want project", subject)
	}
	if remotes := git(t, dest, "remote"); remotes != "" {
		t.Errorf("the copy must have no remote, has %q", remotes)
	}
	if git(t, dest, "config", "core.autocrlf") != "false" || git(t, dest, "config", "core.eol") != "lf" {
		t.Error("the copy must keep the repository's line endings")
	}
	if err := Prepare(context.Background(), Project{Commit: commit}, task, source, dest); err == nil {
		t.Error("preparing into an existing folder must be refused")
	}

	// PrepareBase leaves the setup out: the original program.
	base := filepath.Join(t.TempDir(), "base")
	if err := PrepareBase(context.Background(), Project{Commit: commit}, source, base); err != nil {
		t.Fatal(err)
	}
	content, _ = os.ReadFile(filepath.Join(base, "Order.java"))
	if string(content) != "class Order {}\n" {
		t.Errorf("without the setup: %q", content)
	}

	classes, err := CopyHiddenTests(task, dest)
	if err != nil || strings.Join(classes, ",") != "BenchmarkZ1Tests" {
		t.Fatalf("hidden tests: %v %v", classes, err)
	}
	if _, err := os.Stat(filepath.Join(dest, "src", "test", "BenchmarkZ1Tests.java")); err != nil {
		t.Error("the hidden test is not at its path")
	}
	if err := ApplySolution(context.Background(), task, dest); err != nil {
		t.Fatal(err)
	}
	content, _ = os.ReadFile(filepath.Join(dest, "Order.java"))
	if string(content) != "class Order { int fixed; }\n" {
		t.Errorf("after the solution: %q", content)
	}
}

// TestPrepareCommitsTheBaseline: a project's baseline patch is applied and
// committed before the task, so the team starts from a green project and
// git shows only the team's changes.
func TestPrepareCommitsTheBaseline(t *testing.T) {
	if _, err := exec.LookPath("git"); err != nil {
		t.Skip("git is not installed")
	}
	source := t.TempDir()
	git(t, source, "init", "-q")
	os.WriteFile(filepath.Join(source, "Rule.java"), []byte("class Rule { int old; }\n"), 0o644)
	git(t, source, "add", ".")
	git(t, source, "commit", "-q", "-m", "first")
	commit := git(t, source, "rev-parse", "HEAD")

	folder := t.TempDir()
	os.WriteFile(filepath.Join(folder, "baseline.patch"), []byte(`diff --git a/Rule.java b/Rule.java
--- a/Rule.java
+++ b/Rule.java
@@ -1 +1 @@
-class Rule { int old; }
+class Rule { int green; }
`), 0o644)
	project := Project{Commit: commit, BaselinePatch: "baseline.patch", Folder: folder}
	task := Task{ID: "Z2", Folder: t.TempDir()}

	dest := filepath.Join(t.TempDir(), "project")
	if err := Prepare(context.Background(), project, task, source, dest); err != nil {
		t.Fatal(err)
	}
	content, _ := os.ReadFile(filepath.Join(dest, "Rule.java"))
	if string(content) != "class Rule { int green; }\n" {
		t.Errorf("after the baseline: %q", content)
	}
	if status := git(t, dest, "status", "--porcelain"); status != "" {
		t.Errorf("the baseline must be committed: %q", status)
	}
	// Prepare folds the baseline into the one commit "project".
	if subject := git(t, dest, "log", "-1", "--format=%s"); subject != "project" {
		t.Errorf("the last commit is %q", subject)
	}
	// PrepareBase keeps the history: it is the original program the golden
	// files are recorded on, and no team works there.
	base := filepath.Join(t.TempDir(), "base")
	if err := PrepareBase(context.Background(), project, source, base); err != nil {
		t.Fatal(err)
	}
	if subject := git(t, base, "log", "-1", "--format=%s"); subject != "benchmark baseline" {
		t.Errorf("the base's last commit is %q", subject)
	}
}

func TestGoalTestsLeaveOutTheGuards(t *testing.T) {
	task := Task{GuardTests: []string{"BenchmarkC2BehaviorTests", "BenchmarkC2ArchitectureTests"}}
	hidden := []string{"BenchmarkC2ArchitectureTests", "BenchmarkC2BehaviorTests", "BenchmarkC2Tests"}
	if got := GoalTests(task, hidden); len(got) != 1 || got[0] != "BenchmarkC2Tests" {
		t.Errorf("goal tests = %v, want [BenchmarkC2Tests]", got)
	}
	if got := GoalTests(Task{}, hidden); len(got) != 3 {
		t.Errorf("without guards every hidden test is a goal test, got %v", got)
	}
}

// TestTheNotjusttoursTaskSet checks the task set: the module extraction Y1
// (category E) and the cycle repairs Z1 and Z2 (category R), each in three
// task texts (A, B, C). The repairs start from a setup that leaves the
// module checks red; the extraction starts from the green baseline. Every
// task is guarded.
func TestTheNotjusttoursTaskSet(t *testing.T) {
	project, tasks, err := Load(filepath.Join("..", "..", "benchmark", "tasks", "notjusttours"))
	if err != nil {
		t.Fatal(err)
	}
	ids := []string{"Y1A", "Y1B", "Y1C", "Z1A", "Z1B", "Z1C", "Z2A", "Z2B", "Z2C"}
	if project.Name != "notjusttours" || len(project.Commit) != 40 || len(tasks) != len(ids) {
		t.Fatalf("project %+v, %d tasks", project, len(tasks))
	}
	if !isSnapshot(filepath.Join("..", "..", project.Repository)) {
		t.Errorf("the project must be the snapshot in test-projects, is %q", project.Repository)
	}
	for i, task := range tasks {
		want := ids[i]
		repair := strings.HasPrefix(want, "Z")
		category := "E"
		if repair {
			category = "R"
		}
		if task.ID != want || task.Category != category || len(task.GuardTests) != 2 {
			t.Errorf("task %d: want %s in category %s with two guard tests, got %+v", i, want, category, task)
		}
		if task.Task == "" || task.SetupBreaksBuild || len(task.ExpectedFiles) == 0 {
			t.Errorf("%s is incomplete (text, setup that builds, files): %+v", task.ID, task)
		}
		if repair != (task.SetupPatch != "") {
			t.Errorf("%s: a repair has a setup patch, the extraction none, got %q", task.ID, task.SetupPatch)
		}
		files := []string{task.SolutionPatch, task.HiddenTests}
		if repair {
			files = append(files, task.SetupPatch)
		}
		for _, file := range files {
			if _, err := os.Stat(filepath.Join(task.Folder, file)); err != nil {
				t.Errorf("%s: %v", task.ID, err)
			}
		}
	}
	if guarded := checkGuardedTasks(t, tasks); guarded != len(ids) {
		t.Errorf("%d tasks with guard tests, want all %d", guarded, len(ids))
	}
	if _, err := Find(tasks, "Z9"); err == nil {
		t.Error("an unknown task must be an error")
	}
}

// TestPrepareCopiesASnapshot: a source without .git (a snapshot like
// test-projects/notjusttours) is copied byte for byte, and the setup is
// applied on it as on a clone.
func TestPrepareCopiesASnapshot(t *testing.T) {
	if _, err := exec.LookPath("git"); err != nil {
		t.Skip("git is not installed")
	}
	source := t.TempDir()
	os.MkdirAll(filepath.Join(source, "src"), 0o755)
	os.WriteFile(filepath.Join(source, "src", "Order.java"), []byte("class Order {}\n"), 0o644)
	if !isSnapshot(source) {
		t.Fatal("a folder without .git is a snapshot")
	}

	folder := t.TempDir()
	os.WriteFile(filepath.Join(folder, "setup.patch"), []byte(`diff --git a/src/Order.java b/src/Order.java
--- a/src/Order.java
+++ b/src/Order.java
@@ -1 +1 @@
-class Order {}
+class Order { int broken; }
`), 0o644)
	task := Task{ID: "Z1", SetupPatch: "setup.patch", Folder: folder}

	dest := filepath.Join(t.TempDir(), "project")
	if err := Prepare(context.Background(), Project{Commit: "not used for a snapshot"}, task, source, dest); err != nil {
		t.Fatal(err)
	}
	content, _ := os.ReadFile(filepath.Join(dest, "src", "Order.java"))
	if string(content) != "class Order { int broken; }\n" {
		t.Errorf("after the setup: %q", content)
	}
	if status := git(t, dest, "status", "--porcelain"); status != "" {
		t.Errorf("the setup must be committed: %q", status)
	}
	if count := git(t, dest, "rev-list", "--count", "HEAD"); count != "1" {
		t.Errorf("the history has %s commits, want 1", count)
	}
	if _, err := os.Stat(filepath.Join(source, ".git")); !os.IsNotExist(err) {
		t.Error("the snapshot itself must stay untouched")
	}
}

func checkGuardedTasks(t *testing.T, tasks []Task) int {
	t.Helper()
	guarded := 0
	for _, task := range tasks {
		if len(task.GuardTests) == 0 {
			continue
		}
		guarded++
		patches, err := WrongSolutions(task)
		if err != nil || len(patches) < 2 {
			t.Errorf("%s: wrong solutions = %v, %v; want at least 2", task.ID, patches, err)
		}
		hidden := map[string]bool{}
		filepath.WalkDir(filepath.Join(task.Folder, task.HiddenTests), func(path string, entry os.DirEntry, err error) error {
			if err == nil && !entry.IsDir() {
				hidden[filepath.Base(path)] = true
			}
			return err
		})
		for _, guard := range task.GuardTests {
			if !hidden[guard+".java"] {
				t.Errorf("%s: the guard test %s is not among the hidden tests", task.ID, guard)
			}
		}
		// One architecture golden and at least one behaviour golden
		// (behavior.json, or one per property like behavior-p4.json).
		goldenFolder := filepath.Join(task.Folder, task.HiddenTests, "src", "test", "resources", "benchmark", task.ID)
		if _, err := os.Stat(filepath.Join(goldenFolder, "architecture.json")); err != nil {
			t.Errorf("%s: golden file: %v", task.ID, err)
		}
		if behaviour, _ := filepath.Glob(filepath.Join(goldenFolder, "behavior*.json")); len(behaviour) == 0 {
			t.Errorf("%s: no behaviour golden file in %s", task.ID, goldenFolder)
		}
	}
	return guarded
}

func TestSaveGoldenCopiesTheRecordedFiles(t *testing.T) {
	task := Task{ID: "X1", HiddenTests: "hidden", Folder: t.TempDir()}
	project := t.TempDir()
	if _, err := SaveGolden(task, project); err == nil {
		t.Error("without recorded files SaveGolden must fail")
	}
	recorded := filepath.Join(project, "src", "test", "resources", "benchmark", "X1")
	if err := os.MkdirAll(recorded, 0o755); err != nil {
		t.Fatal(err)
	}
	if err := os.WriteFile(filepath.Join(recorded, "behavior.json"), []byte("{}\n"), 0o644); err != nil {
		t.Fatal(err)
	}
	names, err := SaveGolden(task, project)
	if err != nil || len(names) != 1 || names[0] != "behavior.json" {
		t.Fatalf("saved %v, %v", names, err)
	}
	saved, err := os.ReadFile(filepath.Join(task.Folder, "hidden", "src", "test", "resources", "benchmark", "X1", "behavior.json"))
	if err != nil || string(saved) != "{}\n" {
		t.Errorf("saved file %q, %v", saved, err)
	}
}
