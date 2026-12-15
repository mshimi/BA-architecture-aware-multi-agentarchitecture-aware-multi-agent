package main

import (
	"os"
	"os/exec"
	"path/filepath"
	"strings"
	"testing"

	"multi_agent/internal/llm"
	"multi_agent/internal/manager"
	"multi_agent/internal/orchestration"
	"multi_agent/internal/telemetry"
	"multi_agent/internal/version"
)

func TestToolVersion(t *testing.T) {
	dir := t.TempDir()
	if commit, dirty := toolVersion(dir); commit != "" || !dirty {
		t.Errorf("outside a git repository the version is not known: %q, %v", commit, dirty)
	}

	run := func(args ...string) {
		command := exec.Command("git", args...)
		command.Dir = dir
		command.Env = append(os.Environ(), "GIT_AUTHOR_NAME=t", "GIT_AUTHOR_EMAIL=t@t", "GIT_COMMITTER_NAME=t", "GIT_COMMITTER_EMAIL=t@t")
		if output, err := command.CombinedOutput(); err != nil {
			t.Fatalf("git %v: %v\n%s", args, err, output)
		}
	}
	run("init", "-q")
	if err := os.WriteFile(filepath.Join(dir, "main.go"), []byte("package main\n"), 0o644); err != nil {
		t.Fatal(err)
	}
	run("add", "--all")
	run("commit", "-q", "-m", "start")

	commit, dirty := toolVersion(dir)
	if len(commit) != 40 || dirty {
		t.Errorf("a clean repository: %q, dirty %v", commit, dirty)
	}
	if err := os.WriteFile(filepath.Join(dir, "main.go"), []byte("package main\n\nfunc main() {}\n"), 0o644); err != nil {
		t.Fatal(err)
	}
	if again, dirty := toolVersion(dir); again != commit || !dirty {
		t.Errorf("a changed file makes it dirty: %q, %v", again, dirty)
	}
}

// testSetup is runSetup with the default policy and manager settings.
func testSetup(t *testing.T, effort, managerEffort string, gate bool) telemetry.Setup {
	t.Helper()
	cfg := config{LLM: llm.Config{Effort: effort}, Efforts: roleEfforts(effort, managerEffort, ""), Gate: gate}
	return runSetup(t.TempDir(), cfg, orchestration.DefaultPolicy, manager.DefaultConfig)
}

// defaultConfigHash is the config hash of the default settings.
func defaultConfigHash() string {
	return version.ConfigHash(settings(orchestration.DefaultPolicy, manager.DefaultConfig))
}

func TestRunSetupNamesTheLimits(t *testing.T) {
	setup := testSetup(t, "medium", "", false)
	for _, role := range []string{"manager", "coder", "tester", "default"} {
		limit, found := setup.Limits[role]
		if !found || limit.MaxSteps == 0 || limit.MaxTokens == 0 || limit.TimeoutSeconds == 0 {
			t.Errorf("%s: %+v (found %v)", role, limit, found)
		}
	}
	if setup.Limits["coder"].MaxTokens != 150_000 || setup.MaxRunTokens != 500_000 || setup.TokenCounting == "" ||
		setup.Effort != "medium" || setup.MaxAnswer != 16000 {
		t.Errorf("setup: %+v", setup)
	}
}

func TestSeriesRefusals(t *testing.T) {
	clean := telemetry.Setup{Harness: "v2.0.0"}
	dirty := telemetry.Setup{Harness: "v2.0.0", ToolDirty: true}
	tests := []struct {
		name  string
		setup telemetry.Setup
		tags  []string
		want  string
	}{
		{"dirty tree", dirty, []string{"v2.0.0"}, "the program has uncommitted changes"},
		{"no tag", clean, nil, "HEAD carries no version tag (v*)"},
		{"other tags only", clean, []string{"experiment-v2"}, "HEAD carries no version tag (v*)"},
		{"tag and constant differ", clean, []string{"v2.0.1"}, "HEAD is tagged v2.0.1 but the program says v2.0.0"},
		{"clean and tagged", clean, []string{"experiment-v2", "v2.0.0"}, ""},
	}
	for _, test := range tests {
		got := checkSeries(test.setup, test.tags)
		if (test.want == "") != (got == "") || !strings.HasPrefix(got, test.want) {
			t.Errorf("%s: got %q", test.name, got)
		}
	}
}

func TestSetupNamesTheProgram(t *testing.T) {
	setup := testSetup(t, "medium", "", false)
	if setup.Harness != version.Harness || len(setup.PromptHash) != 64 || len(setup.ConfigHash) != 64 ||
		setup.Efforts["manager"] != "medium" || setup.Efforts["coder"] != "medium" || setup.Efforts["tester"] != "medium" {
		t.Errorf("setup: %+v", setup)
	}
	if setup.ConfigHash != defaultConfigHash() || setup.PromptHash != version.PromptHash(allPrompts()) {
		t.Error("the hashes are those of the prompts and the settings of the run")
	}
}

// TestPromptsCoverEveryTemplate: the prompt hash covers every layer's
// texts, each listed once.
func TestPromptsCoverEveryTemplate(t *testing.T) {
	names := map[string]string{}
	for _, prompt := range allPrompts() {
		if _, twice := names[prompt.Name]; twice {
			t.Errorf("%s is listed twice", prompt.Name)
		}
		names[prompt.Name] = prompt.Text
	}
	for _, name := range []string{"manager/instructions", "manager/arbiter", "manager/planning-baseline", "manager/repair",
		"manager/plan-schema", "coder/instructions", "tester/instructions", "agents/first-message-coder", "tool/search_code",
		"tool/run_tests", "tool/ri_violations"} {
		if strings.TrimSpace(names[name]) == "" {
			t.Errorf("%s is missing or empty", name)
		}
	}
}

// TestSettingsFollowTheRun: the config hash is of the policy the run uses,
// not of the defaults.
func TestSettingsFollowTheRun(t *testing.T) {
	policy := orchestration.DefaultPolicy
	policy.Retries = 2
	if version.ConfigHash(settings(policy, manager.DefaultConfig)) == defaultConfigHash() {
		t.Error("a changed policy changes the hash")
	}
	defaults := settings(orchestration.DefaultPolicy, manager.DefaultConfig)
	if defaults.Budgets["coder"].MaxTokens != 150_000 || defaults.ManagerBudget.MaxSteps != 25 || defaults.MaxTestRuns != 5 ||
		len(defaults.ToolLimits) == 0 || defaults.Team[0] != "coder" {
		t.Errorf("settings: %+v", defaults)
	}
}

func TestTaskSetFromTheHiddenTests(t *testing.T) {
	folder := filepath.Join("..", "..", "benchmark", "tasks", "notjusttours")
	hidden := filepath.Join(folder, "M1", "hidden")
	if got := taskSetFolder("", hidden); filepath.Clean(got) != filepath.Clean(folder) {
		t.Errorf("task set of %s: %q", hidden, got)
	}
	if got := taskSetFolder("", t.TempDir()); got != "" {
		t.Errorf("hidden tests outside a task set: %q", got)
	}
	var setup telemetry.Setup
	if err := addTaskSet(&setup, folder); err != nil || len(setup.TaskSetHash) != 64 || len(setup.ProjectCommit) < 7 {
		t.Errorf("setup %+v, err %v", setup, err)
	}
}

func TestEffortsInSetup(t *testing.T) {
	plain := testSetup(t, "medium", "", false)
	routed := testSetup(t, "medium", "high", false)
	if routed.Efforts["manager"] != "high" || routed.Efforts["coder"] != "medium" || routed.Efforts["tester"] != "medium" {
		t.Errorf("efforts: %v", routed.Efforts)
	}
	// The efforts are a condition, not the configuration: the hash is the
	// same, Setup.Efforts and the condition label tell the runs apart.
	if plain.ConfigHash != routed.ConfigHash || plain.ConfigHash != defaultConfigHash() {
		t.Error("the efforts do not change the config hash")
	}
	gated := testSetup(t, "medium", "", true)
	if gated.ConfigHash != plain.ConfigHash || !gated.Gate {
		t.Error("the gate does not change the config hash; Setup.Gate records it")
	}
}

func TestEffortValueIsChecked(t *testing.T) {
	if err := checkEfforts(roleEfforts("medium", "", "mid")); err == nil || err.Error() != `effort must be low, medium or high (got "mid" for the coder)` {
		t.Errorf("got %v", err)
	}
	if err := checkEfforts(roleEfforts("", "", "")); err != nil {
		t.Errorf("no effort at all (Claude Haiku 4.5) is fine: %v", err)
	}
	if err := checkEfforts(roleEfforts("low", "high", "low")); err != nil {
		t.Errorf("valid efforts: %v", err)
	}
}
