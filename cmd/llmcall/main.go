// llmcall lets one worker do one task on a project with a real language
// model, through the agent loop, and prints every step, the result and
// the counts. It is for checking a provider and a role by hand; the API key
// comes from ANTHROPIC_API_KEY or OPENAI_API_KEY.
//
//	llmcall -project <path> -task "Which modules does the project have?"
//	llmcall -role coder -project <copy of a project> -task "..."
//	llmcall -provider openai -model gpt-5 -project <path> -task "..."
//
// The default role, reader, only reads and asks the Repository
// Intelligence, so a check does not change the project. The coder and the
// tester change files and run commands: give them a copy.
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
	"multi_agent/internal/repositoryintelligence"
	"multi_agent/internal/tools"
	"multi_agent/internal/tools/toolset"
)

// reader answers questions about the project without changing it.
var reader = agents.Role{
	Name:         "reader",
	Instructions: "You answer questions about a software project. Look at it with the tools, then call finish with your answer.",
	Capabilities: []tools.Capability{tools.CapabilityRead, tools.CapabilityRepositoryIntelligence},
	Result: tools.Object(map[string]tools.Schema{
		"answer": tools.String("Your answer, in a few sentences."),
	}, "answer"),
}

var roles = map[string]agents.Role{"reader": reader, "coder": agents.Coder, "tester": agents.Tester}

func main() {
	project := flag.String("project", ".", "path to the project")
	providerName := flag.String("provider", "anthropic", "anthropic or openai")
	model := flag.String("model", "claude-sonnet-5", "the model")
	baseURL := flag.String("base-url", "", "another address of the API (optional)")
	roleName := flag.String("role", "reader", "reader, coder or tester")
	task := flag.String("task", "Which modules does the project have?", "the task")
	steps := flag.Int("steps", 10, "the most model calls")
	maxTokens := flag.Int("tokens", 200000, "the most tokens over all model calls")
	flag.Parse()

	role, found := roles[*roleName]
	if !found {
		fail(fmt.Errorf("unknown role %q; the roles are reader, coder and tester", *roleName))
	}
	ctx := context.Background()
	languageModel, err := provider.New(llm.Config{Provider: *providerName, Model: *model, APIKey: os.Getenv(provider.APIKeyVariable(*providerName)), BaseURL: *baseURL})
	if err != nil {
		fail(err)
	}
	repo := repositoryintelligence.New(*project)
	if _, err := repo.Initialize(ctx); err != nil {
		fmt.Fprintln(os.Stderr, "llmcall: the Repository Intelligence could not analyze the project:", err)
	}
	workspace, err := tools.NewWorkspace(*project)
	if err != nil {
		fail(err)
	}
	catalog := toolset.ForProject(workspace, repo)

	runtime := agents.New(languageModel, catalog)
	runtime.OnStep = func(taskID string, step agents.Step) {
		fmt.Printf("== step %d: %s, %d input tokens (%d cached), %d output tokens\n",
			step.Number, step.StopReason, step.Usage.InputTokens, step.Usage.CachedTokens, step.Usage.OutputTokens)
		if step.Text != "" {
			fmt.Println(step.Text)
		}
		for _, call := range step.ToolCalls {
			fmt.Printf("-> %s %s\n", call.Name, shorten(string(call.Arguments), 200))
		}
	}
	outcome := runtime.Run(ctx, agents.Task{ID: "T1", Role: role, Goal: *task, Budget: agents.Budget{MaxSteps: *steps, MaxTokens: *maxTokens}})

	fmt.Printf("== %s after %d steps in %s", outcome.Status, outcome.Steps, outcome.Duration.Round(time.Millisecond))
	if outcome.Error != "" {
		fmt.Printf(": %s", outcome.Error)
	}
	fmt.Println()
	if outcome.Result != nil {
		var result any
		json.Unmarshal(outcome.Result, &result)
		print(result)
	}
	fmt.Printf("== tokens: %d input (%d cached), %d output\n", outcome.Usage.InputTokens, outcome.Usage.CachedTokens, outcome.Usage.OutputTokens)
	fmt.Println("== tool calls")
	print(outcome.ToolCalls)
	fmt.Println("== catalog stats")
	print(catalog.Stats())
}

func shorten(text string, limit int) string {
	text = strings.ReplaceAll(text, "\n", " ")
	if len(text) > limit {
		return text[:limit] + "..."
	}
	return text
}

func print(value any) {
	data, _ := json.MarshalIndent(value, "", "  ")
	fmt.Println(string(data))
}

func fail(err error) {
	fmt.Fprintln(os.Stderr, "llmcall:", err)
	os.Exit(1)
}
