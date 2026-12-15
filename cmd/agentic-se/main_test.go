package main

import (
	"os"
	"os/exec"
	"path/filepath"
	"strings"
	"testing"

	"multi_agent/internal/agents"
	"multi_agent/internal/manager"
	"multi_agent/internal/orchestration"
)

func TestCheckFreshCopy(t *testing.T) {
	project := t.TempDir()
	hidden := t.TempDir()
	run := func(args ...string) {
		command := exec.Command("git", args...)
		command.Dir = project
		command.Env = append(os.Environ(), "GIT_AUTHOR_NAME=t", "GIT_AUTHOR_EMAIL=t@t", "GIT_COMMITTER_NAME=t", "GIT_COMMITTER_EMAIL=t@t")
		if output, err := command.CombinedOutput(); err != nil {
			t.Fatalf("git %v: %v\n%s", args, err, output)
		}
	}
	write := func(path, content string) {
		if err := os.MkdirAll(filepath.Dir(path), 0o755); err != nil {
			t.Fatal(err)
		}
		if err := os.WriteFile(path, []byte(content), 0o644); err != nil {
			t.Fatal(err)
		}
	}
	write(filepath.Join(hidden, "src", "test", "java", "HiddenTests.java"), "class HiddenTests {}")
	run("init", "-q")
	write(filepath.Join(project, "A.java"), "class A {}")
	run("add", "--all")
	run("commit", "-q", "-m", "start")

	if err := checkFreshCopy(project, hidden); err != nil {
		t.Fatalf("a fresh copy was refused: %v", err)
	}

	// A copy that holds the hidden test, e.g. from an earlier evaluation.
	write(filepath.Join(project, "src", "test", "java", "HiddenTests.java"), "class HiddenTests {}")
	if err := checkFreshCopy(project, hidden); err == nil || !strings.Contains(err.Error(), "not a fresh copy") {
		t.Errorf("a used copy must be refused, got %v", err)
	}
	run("add", "--all")
	run("commit", "-q", "-m", "hidden test committed")
	if err := checkFreshCopy(project, hidden); err == nil || !strings.Contains(err.Error(), "HiddenTests.java") {
		t.Errorf("a copy with the hidden test must be refused, got %v", err)
	}
}

func TestModelFailure(t *testing.T) {
	ok := manager.Report{Planning: []agents.Outcome{{TaskID: "plan", Status: agents.StatusFinished}},
		Runs: []orchestration.Run{{Tasks: []orchestration.TaskRun{{ID: "T1", Outcome: &agents.Outcome{Status: agents.StatusFinished}}}}}}
	if failure := modelFailure(ok); failure != "" {
		t.Errorf("no failed model call, got %q", failure)
	}
	broken := manager.Report{Planning: []agents.Outcome{{TaskID: "plan", Status: agents.StatusFailed,
		Error: "anthropic: remote error: tls: bad record MAC"}}}
	if failure := modelFailure(broken); !strings.Contains(failure, "plan: anthropic: remote error") {
		t.Errorf("the manager's failed call, got %q", failure)
	}
	workerBroken := manager.Report{Runs: []orchestration.Run{{Tasks: []orchestration.TaskRun{
		{ID: "T1", Outcome: &agents.Outcome{Status: agents.StatusFinished}},
		{ID: "T2", Outcome: &agents.Outcome{Status: agents.StatusFailed, Error: "anthropic: 529 overloaded"}},
	}}}}
	if failure := modelFailure(workerBroken); failure != "T2: anthropic: 529 overloaded" {
		t.Errorf("a worker's failed call, got %q", failure)
	}
}
