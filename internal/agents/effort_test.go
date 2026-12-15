package agents

import (
	"context"
	"testing"

	"multi_agent/internal/llm"
	"multi_agent/internal/tools"
)

func TestEffortPerRole(t *testing.T) {
	run := func(role string) (*scriptedLLM, Outcome) {
		model := &scriptedLLM{responses: []llm.Response{
			calls(call("1", "upper", `{"text":"x"}`)),
			calls(call("2", "finish", `{"status":"done","summary":"x"}`)),
		}}
		runtime := New(model, tools.NewCatalog(upperTool{}))
		runtime.Efforts = map[string]string{"manager": "high", "coder": "low"}
		runtime.ClientEffort = "medium"
		named := reader
		named.Name = role
		outcome := runtime.Run(context.Background(), Task{ID: "T", Role: named, Goal: "x", Budget: Budget{MaxSteps: 5}})
		return model, outcome
	}
	for role, want := range map[string]string{"manager": "high", "coder": "low", "tester": ""} {
		model, outcome := run(role)
		for i, request := range model.requests {
			if request.Effort != want {
				t.Errorf("%s request %d: effort %q, want %q", role, i+1, request.Effort, want)
			}
		}
		named := want
		if named == "" {
			named = "medium" // the client's
		}
		if outcome.Effort != named {
			t.Errorf("%s outcome: %q, want %q", role, outcome.Effort, named)
		}
	}
}
