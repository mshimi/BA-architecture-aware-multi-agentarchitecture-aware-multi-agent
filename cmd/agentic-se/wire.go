package main

import (
	"context"
	"errors"
	"fmt"
	"os"
	"path/filepath"
	"strings"
	"time"

	"multi_agent/internal/agents"
	"multi_agent/internal/benchmark"
	"multi_agent/internal/evaluation"
	"multi_agent/internal/llm/provider"
	"multi_agent/internal/manager"
	"multi_agent/internal/orchestration"
	"multi_agent/internal/persistence/runstore"
	"multi_agent/internal/repositoryintelligence"
	"multi_agent/internal/repositoryintelligence/taskcontext"
	"multi_agent/internal/tools"
	"multi_agent/internal/tools/intelligence"
	"multi_agent/internal/tools/toolset"
	"multi_agent/internal/trace"
)

// team is everything a run needs, wired together once by buildTeam.
type team struct {
	manager   *manager.TeamManager
	runtime   *agents.Runtime
	evaluator evaluation.Evaluator
	repo      repositoryintelligence.RepositoryIntelligence

	// before are the module rules broken when the run started: the gate's
	// baseline, and what the evaluation compares with. beforeKnown is false
	// for a project the Repository Intelligence cannot analyse.
	before      []string
	beforeKnown bool
}

// buildTeam wires the layers together, from the provider to the team
// manager: the model, the Repository Intelligence, the workspace and the
// tools, the agent runtime, the roles and the orchestrator, the manager,
// and the evaluator. The tools, the prepared contexts, the gate and the
// evaluation share one Repository Intelligence, so they all see the team's
// changes. The recorder (optional) is told every step.
func buildTeam(ctx context.Context, cfg config, policy orchestration.Policy, managerConfig manager.Config, recorder *trace.Recorder) (team, error) {
	model, err := provider.New(cfg.LLM)
	if err != nil {
		return team{}, err
	}
	repo := repositoryintelligence.New(cfg.ProjectPath)
	if _, err := repo.Initialize(ctx); err != nil {
		fmt.Fprintln(os.Stderr, "agentic-se: the Repository Intelligence could not analyze the project:", err)
	}
	workspace, err := tools.NewWorkspace(cfg.ProjectPath)
	if err != nil {
		return team{}, err
	}
	toolSet := toolset.ForProject(workspace, repo)

	runtime := agents.New(model, toolSet)
	runtime.Efforts, runtime.ClientEffort = cfg.Efforts, cfg.LLM.Effort
	runtime.OnStep = func(taskID string, step agents.Step) {
		var names []string
		for _, call := range step.ToolCalls {
			names = append(names, call.Name)
		}
		fmt.Printf("   %s step %d: %s\n", taskID, step.Number, strings.Join(names, ", "))
	}
	if recorder != nil {
		runtime.Tracer = recorder
	}

	roles := manager.RolesFor(cfg.Mode, cfg.Gate, agents.Coder, agents.Tester)
	orchestrator := orchestration.New(runtime, roles, policy, runstore.New(cfg.RunsPath))
	orchestrator.ArchitectureTests = cfg.ArchitectureTests
	orchestrator.OnTask = func(task orchestration.TaskRun) {
		fmt.Printf("%s (%s): %s %s\n", task.ID, task.Role, task.State, task.Reason)
		if recorder != nil {
			recorder.Record(trace.Event{Kind: trace.KindTaskState, Task: task.ID, Role: task.Role,
				Status: string(task.State), Reason: task.Reason, Step: task.Attempts})
		}
	}

	managerConfig.Mode = cfg.Mode
	managerConfig.Gate = cfg.Gate
	// The manager's plan is checked against the project (paths of the
	// tasks' facts) when it is handed in.
	managerConfig.Project = newProject(workspace)
	managerConfig.ArchitectureTests = cfg.ArchitectureTests
	// The prepared contexts: in repository_intelligence the manager and every
	// worker start with one, in ri_manager only the manager, in the baseline
	// nobody.
	prepared := agents.RepositoryContext{Repo: repo, Budget: taskcontext.DefaultBudget, QuestionsFor: manager.RoleName}
	switch cfg.Mode {
	case manager.ModeRepositoryIntelligence:
		orchestrator.Context = prepared
		managerConfig.Context = prepared
	case manager.ModeManagerIntelligence:
		managerConfig.Context = prepared
	}
	// The manager asks which files the team created, so that a failing test
	// of the team's own starts no repair.
	managerConfig.OwnFiles = func(ctx context.Context) []string { return evaluation.CreatedFiles(ctx, workspace) }
	teamManager := manager.New(runtime, orchestrator, managerConfig)
	teamManager.OnPlan = func(plan manager.PlanResponse) {
		showPlan(plan)
		if recorder != nil {
			recorder.Record(trace.Event{Kind: trace.KindPlan, Data: plan})
		}
	}

	result := team{
		manager: teamManager,
		runtime: runtime,
		repo:    repo,
		evaluator: evaluation.Evaluator{Workspace: workspace, Repo: repo, TestTimeout: 30 * time.Minute,
			HiddenTests: cfg.HiddenTests, ArchitectureTests: cfg.ArchitectureTests, SkipFullSuite: !cfg.FullSuite},
	}
	// The hidden tests' task (the folder above them holds task.json) tells
	// the evaluation which properties to judge; a hidden folder outside a
	// task set has none, and the evaluation stays as it was.
	if cfg.HiddenTests != "" {
		if task, err := benchmark.LoadTask(filepath.Dir(cfg.HiddenTests)); err == nil {
			result.evaluator.Task = &task
		}
	}
	// The run's snapshot of the module rules is the gate's baseline: an
	// explicit ri_violations says what existed when the run started and what
	// the team introduced since (every RI mode); with -gate the engine also
	// checks after every write. Without a snapshot (a project the
	// Repository Intelligence cannot analyse) there is no gate: it would
	// fail on every write. A project without module rules is no problem.
	snapshot, err := intelligence.Gate{Repo: repo}.Snapshot(ctx)
	switch {
	case err == nil:
		result.before, result.beforeKnown = snapshot.Lines, true
	case !errors.Is(err, repositoryintelligence.ErrNotSupported):
		fmt.Fprintln(os.Stderr, "agentic-se: the architecture violations before the task are not known:", err)
	}
	if cfg.Mode != manager.ModeBaseline && result.beforeKnown {
		runtime.Gate = intelligence.Gate{Repo: repo, Before: snapshot}
		runtime.GateAfterWrites = cfg.Gate
	}
	return result, nil
}

// violationsBefore is the snapshot for the trace: the list when it is
// known ([] for none, so that a run with no violations is told from a
// trace without the snapshot), nil when not.
func (t team) violationsBefore() []string {
	if !t.beforeKnown {
		return nil
	}
	if t.before == nil {
		return []string{}
	}
	return t.before
}

// showPlan prints a plan as the manager handed it in.
func showPlan(plan manager.PlanResponse) {
	fmt.Println("== plan:", plan.Interpretation)
	for _, task := range plan.Tasks {
		fmt.Printf("   %s (%s) after %v: %s\n", task.ID, task.Role, task.DependsOn, task.Goal)
		for _, file := range task.Facts.Files {
			if file.To != "" {
				fmt.Printf("      - %s %s -> %s\n", file.Role, file.Path, file.To)
			} else {
				fmt.Printf("      - %s %s\n", file.Role, file.Path)
			}
		}
	}
}
