// runplan runs an execution plan from a JSON file with the orchestrator,
// as the team manager will hand it over, and saves the run. It is for
// trying plans by hand until the manager writes them; the API key comes
// from ANTHROPIC_API_KEY or OPENAI_API_KEY.
//
//	runplan -project <copy of a project> -plan plan.json
//
// plan.json:
//
//	{"Summary": "...", "Tasks": [
//	  {"ID": "T1", "Role": "coder", "Goal": "..."},
//	  {"ID": "T2", "Role": "tester", "Goal": "...", "DependsOn": ["T1"]}]}
//
// The coder and the tester change files and run builds: give a copy.
package main

import (
	"context"
	"encoding/json"
	"flag"
	"fmt"
	"os"
	"strings"
	"time"

	"multi_agent/internal/agents"
	"multi_agent/internal/llm"
	"multi_agent/internal/llm/provider"
	"multi_agent/internal/orchestration"
	"multi_agent/internal/persistence/runstore"
	"multi_agent/internal/repositoryintelligence"
	"multi_agent/internal/repositoryintelligence/taskcontext"
	"multi_agent/internal/tools"
	"multi_agent/internal/tools/toolset"
)

func main() {
	project := flag.String("project", ".", "path to the project")
	planPath := flag.String("plan", "plan.json", "the execution plan, as JSON")
	runsPath := flag.String("runs", "runs", "the folder the runs are saved in")
	providerName := flag.String("provider", "anthropic", "anthropic or openai")
	model := flag.String("model", "claude-sonnet-5", "the model")
	baseURL := flag.String("base-url", "", "another address of the API (optional)")
	prepare := flag.Bool("prepared-context", true, "give every task a context prepared by the Repository Intelligence")
	flag.Parse()

	content, err := os.ReadFile(*planPath)
	if err != nil {
		fail(err)
	}
	var plan orchestration.ExecutionPlan
	if err := json.Unmarshal(content, &plan); err != nil {
		fail(fmt.Errorf("%s is not an execution plan: %w", *planPath, err))
	}

	ctx := context.Background()
	languageModel, err := provider.New(llm.Config{Provider: *providerName, Model: *model, APIKey: os.Getenv(provider.APIKeyVariable(*providerName)), BaseURL: *baseURL})
	if err != nil {
		fail(err)
	}
	repo := repositoryintelligence.New(*project)
	if _, err := repo.Initialize(ctx); err != nil {
		fmt.Fprintln(os.Stderr, "runplan: the Repository Intelligence could not analyze the project:", err)
	}
	workspace, err := tools.NewWorkspace(*project)
	if err != nil {
		fail(err)
	}
	catalog := toolset.ForProject(workspace, repo)
	runtime := agents.New(languageModel, catalog)
	runtime.OnStep = func(taskID string, step agents.Step) {
		var names []string
		for _, call := range step.ToolCalls {
			names = append(names, call.Name)
		}
		fmt.Printf("   %s step %d: %s %s (%d tokens)\n", taskID, step.Number, step.StopReason, strings.Join(names, ", "),
			step.Usage.InputTokens+step.Usage.OutputTokens)
	}
	orchestrator := orchestration.New(runtime, []agents.Role{agents.Coder, agents.Tester}, orchestration.DefaultPolicy, runstore.New(*runsPath))
	if *prepare {
		orchestrator.Context = agents.RepositoryContext{Repo: repo, Budget: taskcontext.DefaultBudget}
	}
	orchestrator.OnTask = func(task orchestration.TaskRun) {
		fmt.Printf("%s (%s): %s %s\n", task.ID, task.Role, task.State, task.Reason)
	}

	run, err := orchestrator.Run(ctx, plan)
	if err != nil {
		fail(err)
	}
	fmt.Printf("== run %s: %s in %s, %d input tokens (%d cached), %d output tokens; saved in %s\n",
		run.ID, run.Status, run.Ended.Sub(run.Started).Round(time.Millisecond),
		run.Usage.InputTokens, run.Usage.CachedTokens, run.Usage.OutputTokens, *runsPath)
	for _, task := range run.Tasks {
		if task.Outcome != nil && task.Outcome.Result != nil {
			fmt.Printf("%s result: %s\n", task.ID, task.Outcome.Result)
		}
	}
}

func fail(err error) {
	fmt.Fprintln(os.Stderr, "runplan:", err)
	os.Exit(1)
}
