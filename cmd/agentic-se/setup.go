package main

import (
	"encoding/json"
	"fmt"
	"os"
	"os/exec"
	"path/filepath"
	"strings"

	"multi_agent/internal/agents"
	"multi_agent/internal/benchmark"
	"multi_agent/internal/llm"
	"multi_agent/internal/manager"
	"multi_agent/internal/orchestration"
	"multi_agent/internal/telemetry"
	"multi_agent/internal/tools"
	"multi_agent/internal/tools/toolset"
	"multi_agent/internal/version"
)

// tokenCounting says what the token limits count (llm.Usage.Counted).
const tokenCounting = "new input and output tokens; cached input is not counted"

// runSetup is what this run is made with: the commit of this program, read
// in toolDir (the commands are run from the repository's root), the
// model's effort and the effort of every role (see roleEfforts), the gate,
// and the limits of every role from the policy and the manager's settings
// the run actually uses. The hashes name the prompts and the settings.
func runSetup(toolDir string, cfg config, policy orchestration.Policy, managerConfig manager.Config) telemetry.Setup {
	commit, dirty := toolVersion(toolDir)
	setup := telemetry.Setup{
		ToolCommit:    commit,
		ToolDirty:     dirty,
		Limits:        map[string]telemetry.Limit{manager.RoleName: limitOf(managerConfig.Budget), "default": limitOf(policy.DefaultBudget)},
		MaxRunTokens:  policy.MaxRunTokens,
		TokenCounting: tokenCounting,
		Effort:        cfg.LLM.Effort,
		Gate:          cfg.Gate,
		MaxAnswer:     llm.DefaultMaxTokens,
		Harness:       version.Harness,
		PromptHash:    version.PromptHash(allPrompts()),
		ConfigHash:    version.ConfigHash(settings(policy, managerConfig)),
		Efforts:       cfg.Efforts,
	}
	for role, budget := range policy.Budgets {
		setup.Limits[role] = limitOf(budget)
	}
	return setup
}

// allPrompts is every prompt template of the harness, in a fixed order:
// the manager's, the agents', and every tool's description and input
// schema. cmd/prompts lists the same (two main packages cannot share it).
func allPrompts() []version.Prompt {
	var prompts []version.Prompt
	for _, list := range [][]agents.Prompt{manager.Prompts(), agents.Prompts()} {
		for _, prompt := range list {
			prompts = append(prompts, version.Prompt{Name: prompt.Name, Text: prompt.Text})
		}
	}
	for _, definition := range toolset.Definitions() {
		schema, _ := json.Marshal(definition.InputSchema)
		prompts = append(prompts, version.Prompt{Name: "tool/" + definition.Name, Text: definition.Description + "\n" + string(schema)})
	}
	return prompts
}

// settings is what changes a run's behaviour besides the prompts, for the
// config hash: the policy and the manager's settings of this run, and the
// program's constants.
func settings(policy orchestration.Policy, managerConfig manager.Config) version.Settings {
	coder, tester := policy.Team()
	result := version.Settings{
		Budgets:          map[string]version.Budget{},
		DefaultBudget:    budgetOf(policy.DefaultBudget),
		MaxRunTokens:     policy.MaxRunTokens,
		MaxParallel:      policy.MaxParallel,
		Retries:          policy.Retries,
		FixedTeam:        policy.FixedTeam,
		Team:             []string{coder, tester},
		ManagerBudget:    budgetOf(managerConfig.Budget),
		MaxRepairs:       managerConfig.MaxRepairs,
		ArbiterAllowance: budgetOf(managerConfig.ArbiterAllowance),
		DefaultMaxSteps:  agents.DefaultMaxSteps,
		ToolLimits:       map[string]version.ToolLimit{},
		StepMaxBytes:     tools.StepMaxBytes,
		MaxTestRuns:      agents.Coder.MaxTestRuns,
		MaxAnswer:        llm.DefaultMaxTokens,
	}
	for role, budget := range policy.Budgets {
		result.Budgets[role] = budgetOf(budget)
	}
	for name, limit := range toolset.Limits() {
		result.ToolLimits[name] = version.ToolLimit{MaxBytes: limit.MaxBytes, KeepTail: limit.Keep == tools.KeepTail, Notice: limit.Notice}
	}
	return result
}

func budgetOf(budget agents.Budget) version.Budget {
	return version.Budget{MaxSteps: budget.MaxSteps, MaxTokens: budget.MaxTokens, TimeoutSeconds: budget.Timeout.Seconds()}
}

// taskSetFolder is the task set of a run: the -task-set flag, or the
// folder two levels above the hidden tests (<task set>/<task>/hidden) when
// it holds a project.json. "" outside a benchmark.
func taskSetFolder(taskSet, hidden string) string {
	if taskSet != "" || hidden == "" {
		return taskSet
	}
	folder := filepath.Dir(filepath.Dir(filepath.Clean(hidden)))
	if _, err := os.Stat(filepath.Join(folder, "project.json")); err != nil {
		return ""
	}
	return folder
}

// benchmarkTask is the id of the task the hidden tests belong to: the name
// of the folder above them (<task set>/<task>/hidden). "" outside a task set.
func benchmarkTask(taskSet, hidden string) string {
	if taskSetFolder(taskSet, hidden) == "" {
		return ""
	}
	return filepath.Base(filepath.Dir(filepath.Clean(hidden)))
}

// addTaskSet records the task set's hash and the pinned commit of its
// project.
func addTaskSet(setup *telemetry.Setup, folder string) error {
	if folder == "" {
		return nil
	}
	project, _, err := benchmark.Load(folder)
	if err != nil {
		return err
	}
	hash, err := version.TaskSetHash(folder)
	if err != nil {
		return err
	}
	setup.TaskSetHash, setup.ProjectCommit = hash, project.Commit
	return nil
}

// checkSeries says why a run may not be part of a series, or "": the
// program must be committed, and HEAD must carry the tag of exactly this
// harness version, so that neither a bumped constant without a tag nor a
// tag without a bump can produce a record that lies.
func checkSeries(setup telemetry.Setup, tags []string) string {
	if setup.ToolDirty {
		return "the program has uncommitted changes; commit them, tag the commit and run from its worktree"
	}
	var versions []string
	for _, tag := range tags {
		if strings.HasPrefix(tag, "v") {
			versions = append(versions, tag)
		}
	}
	if len(versions) == 0 {
		return "HEAD carries no version tag (v*); tag the commit with " + setup.Harness
	}
	for _, tag := range versions {
		if tag == setup.Harness {
			return ""
		}
	}
	return fmt.Sprintf("HEAD is tagged %s but the program says %s; bump the constant or the tag", strings.Join(versions, ", "), setup.Harness)
}

// headTags are the tags on the commit of a folder.
func headTags(dir string) []string {
	command := exec.Command("git", "tag", "--points-at", "HEAD")
	command.Dir = dir
	output, err := command.Output()
	if err != nil {
		return nil
	}
	return strings.Fields(string(output))
}

func limitOf(budget agents.Budget) telemetry.Limit {
	return telemetry.Limit{MaxSteps: budget.MaxSteps, MaxTokens: budget.MaxTokens, TimeoutSeconds: budget.Timeout.Seconds()}
}

// toolVersion returns the git commit of a folder and whether it has
// changes that are not committed. Outside a git repository the commit is
// empty and the folder counts as changed: the version is not known.
func toolVersion(dir string) (string, bool) {
	commit := projectCommit(dir)
	if commit == "" {
		return "", true
	}
	command := exec.Command("git", "status", "--porcelain")
	command.Dir = dir
	output, err := command.Output()
	return commit, err != nil || strings.TrimSpace(string(output)) != ""
}

// roleEfforts is the effort of every role: the manager's and the workers'
// (coder and tester) when the flags give them, otherwise the one effort of
// the run. It is always filled for all three roles, so that a record names
// every role's effort explicitly.
func roleEfforts(effort, managerEffort, workerEffort string) map[string]string {
	if managerEffort == "" {
		managerEffort = effort
	}
	if workerEffort == "" {
		workerEffort = effort
	}
	return map[string]string{manager.RoleName: managerEffort, agents.Coder.Name: workerEffort, agents.Tester.Name: workerEffort}
}

// checkEfforts refuses an effort the API would refuse after the run had
// started. Empty is allowed: it sends no effort (models without it, e.g.
// Claude Haiku 4.5).
func checkEfforts(efforts map[string]string) error {
	for _, role := range []string{manager.RoleName, agents.Coder.Name, agents.Tester.Name} {
		switch efforts[role] {
		case "", "low", "medium", "high":
		default:
			return fmt.Errorf("effort must be low, medium or high (got %q for the %s)", efforts[role], role)
		}
	}
	return nil
}
