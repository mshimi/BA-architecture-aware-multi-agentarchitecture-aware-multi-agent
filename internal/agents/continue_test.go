package agents

import (
	"context"
	"testing"

	"multi_agent/internal/llm"
)

func TestContinueSendsTheConversationAgain(t *testing.T) {
	earlier := []llm.Message{
		{Role: llm.RoleUser, Text: "Task: plan"},
		{Role: llm.RoleAssistant, ToolCalls: []llm.ToolCall{call("1", "upper", `{"text":"x"}`)}},
		{Role: llm.RoleUser, ToolResults: []llm.ToolResult{{CallID: "1", Content: "UPPER x"}}},
		{Role: llm.RoleAssistant, ToolCalls: []llm.ToolCall{call("2", "finish", `{"status":"done","summary":"questions"}`)}},
		{Role: llm.RoleUser, ToolResults: []llm.ToolResult{{CallID: "2", Content: "result accepted"}}},
	}
	model := &scriptedLLM{responses: []llm.Response{calls(call("3", "finish", `{"status":"done","summary":"planned"}`))}}
	outcome := newRuntime(model).Run(context.Background(), Task{ID: "plan-arbiter", Role: reader, Goal: "You asked: ...", Continue: earlier, Budget: Budget{MaxSteps: 5}})

	first := model.requests[0].Messages
	if outcome.Status != StatusFinished || len(first) != 5 {
		t.Fatalf("got %s, %d messages", outcome.Status, len(first))
	}
	last := first[4]
	if last.Text != "You asked: ..." || len(last.ToolResults) != 1 || last.ToolResults[0].Content != "result accepted" {
		t.Errorf("the last message keeps the finish result and adds the goal: %+v", last)
	}
	if earlier[4].Text != "" {
		t.Error("the earlier conversation must not be changed")
	}
}
