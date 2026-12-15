// toolcall calls one agent tool on a project, as an agent would through
// the catalog, and prints the answer and the call counts. It is for trying
// the tools by hand and for debugging.
//
//	toolcall -project <path> -list
//	toolcall -project <path> -tool ri_trace -args '{"target":"POST /api/cart","callees":2}'
//	toolcall -project <path> -tool read_file -args '{"path":"pom.xml"}' -tool2 read_file -args2 '{"path":"pom.xml"}'
//	toolcall -project <path> -context "Move payment handling out of OrderService" -role coder
package main

import (
	"context"
	"encoding/json"
	"flag"
	"fmt"
	"os"
	"time"

	"multi_agent/internal/agents"
	"multi_agent/internal/manager"
	"multi_agent/internal/repositoryintelligence"
	"multi_agent/internal/repositoryintelligence/taskcontext"
	"multi_agent/internal/tools"
	"multi_agent/internal/tools/toolset"
)

func main() {
	project := flag.String("project", ".", "path to the project")
	list := flag.Bool("list", false, "print the tool definitions the model gets, as JSON")
	tool := flag.String("tool", "", "the tool to call")
	args := flag.String("args", "{}", "the arguments, as a JSON object")
	tool2 := flag.String("tool2", "", "a second tool to call afterwards (optional)")
	args2 := flag.String("args2", "{}", "the arguments of the second tool")
	taskText := flag.String("context", "", "print the prepared context (TaskContext) for this task instead of calling a tool")
	role := flag.String("role", "coder", "the role the context is for")
	flag.Parse()

	ctx := context.Background()
	repo := repositoryintelligence.New(*project)
	start := time.Now()
	if _, err := repo.Initialize(ctx); err != nil {
		fmt.Fprintln(os.Stderr, "toolcall: the Repository Intelligence could not analyze the project:", err)
	}
	workspace, err := tools.NewWorkspace(*project)
	if err != nil {
		fmt.Fprintln(os.Stderr, "toolcall:", err)
		os.Exit(1)
	}
	catalog := toolset.ForProject(workspace, repo)
	fmt.Fprintf(os.Stderr, "ready after %s\n", time.Since(start).Round(time.Millisecond))

	if *taskText != "" {
		// The text exactly as an agent of the role gets it (for the manager
		// with the ri_ questions at the end); the counts from the TaskContext.
		built, err := taskcontext.Build(ctx, repo, taskcontext.Request{Task: *taskText, Role: *role}, taskcontext.DefaultBudget)
		if err != nil {
			fmt.Fprintln(os.Stderr, "toolcall:", err)
			os.Exit(1)
		}
		prepared := agents.RepositoryContext{Repo: repo, Budget: taskcontext.DefaultBudget, QuestionsFor: manager.RoleName}.Prepare(ctx, *role, *taskText)
		fmt.Print(prepared.Text)
		fmt.Printf("== %d tokens, %d types, %d modules, %d violations, %d tests, %d left out\n",
			prepared.Tokens, len(built.Types), len(built.Modules), len(built.Violations), len(built.Tests), prepared.Dropped)
		return
	}
	if *list {
		print(catalog.Definitions())
		return
	}
	if *tool == "" {
		fmt.Fprintln(os.Stderr, "toolcall: give -tool or -list")
		os.Exit(2)
	}
	for _, step := range []struct{ name, args string }{{*tool, *args}, {*tool2, *args2}} {
		if step.name == "" {
			continue
		}
		result := catalog.Call(ctx, step.name, json.RawMessage(step.args))
		fmt.Printf("== %s %s (error: %v, %d characters)\n%s\n", step.name, step.args, result.IsError, len(result.Content), result.Content)
	}
	fmt.Println("== stats")
	print(catalog.Stats())
}

func print(value any) {
	data, _ := json.MarshalIndent(value, "", "  ")
	fmt.Println(string(data))
}
