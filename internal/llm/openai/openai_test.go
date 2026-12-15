package openai

import (
	"context"
	"encoding/json"
	"io"
	"net/http"
	"net/http/httptest"
	"reflect"
	"testing"

	"multi_agent/internal/llm"
)

// conversation has every kind of turn: text, an assistant message with
// tool calls only, and the tool results (one failed) with a follow-up text.
var conversation = llm.Request{
	System: "You are the coder.",
	Tools: []llm.Tool{{
		Name:        "read_file",
		Description: "Reads a file.",
		InputSchema: map[string]any{"type": "object", "properties": map[string]any{"path": map[string]any{"type": "string"}}, "required": []string{"path"}},
	}},
	Messages: []llm.Message{
		{Role: llm.RoleUser, Text: "Fix the order service."},
		{Role: llm.RoleAssistant, ToolCalls: []llm.ToolCall{
			{ID: "call_1", Name: "read_file", Arguments: json.RawMessage(`{"path":"Order.java"}`)},
			{ID: "call_2", Name: "read_file", Arguments: json.RawMessage(`{"path":"../x"}`)},
		}},
		{Role: llm.RoleUser, Text: "Go on.", ToolResults: []llm.ToolResult{
			{CallID: "call_1", Content: "1\tclass Order {}"},
			{CallID: "call_2", Content: "the path is outside the project", IsError: true},
		}},
	},
	MaxTokens: 2000,
}

const wantRequest = `{
  "model": "gpt-5",
  "max_completion_tokens": 2000,
  "tools": [{"type": "function", "function": {"name": "read_file", "description": "Reads a file.",
             "parameters": {"type": "object", "properties": {"path": {"type": "string"}}, "required": ["path"]}}}],
  "messages": [
    {"role": "system", "content": "You are the coder."},
    {"role": "user", "content": "Fix the order service."},
    {"role": "assistant", "content": null, "tool_calls": [
      {"id": "call_1", "type": "function", "function": {"name": "read_file", "arguments": "{\"path\":\"Order.java\"}"}},
      {"id": "call_2", "type": "function", "function": {"name": "read_file", "arguments": "{\"path\":\"../x\"}"}}]},
    {"role": "tool", "tool_call_id": "call_1", "content": "1\tclass Order {}"},
    {"role": "tool", "tool_call_id": "call_2", "content": "ERROR: the path is outside the project"},
    {"role": "user", "content": "Go on."}
  ]
}`

const answer = `{
  "id": "chatcmpl-1", "object": "chat.completion", "model": "gpt-5",
  "choices": [{"index": 0, "finish_reason": "tool_calls", "message": {
    "role": "assistant", "content": "Now I change it.", "refusal": null,
    "tool_calls": [{"id": "call_3", "type": "function", "function": {"name": "apply_patch", "arguments": "{\"edits\":[]}"}},
                   {"id": "call_4", "type": "function", "function": {"name": "git_status", "arguments": ""}}]}}],
  "usage": {"prompt_tokens": 1250, "completion_tokens": 40, "total_tokens": 1290, "prompt_tokens_details": {"cached_tokens": 1000}}
}`

// sameJSON compares two JSON texts by their content, not their layout.
func sameJSON(t *testing.T, got []byte, want string) {
	t.Helper()
	var gotValue, wantValue any
	if err := json.Unmarshal(got, &gotValue); err != nil {
		t.Fatalf("not JSON: %s", got)
	}
	if err := json.Unmarshal([]byte(want), &wantValue); err != nil {
		t.Fatalf("the expected text is not JSON: %v", err)
	}
	if !reflect.DeepEqual(gotValue, wantValue) {
		t.Errorf("got\n%s\nwant\n%s", got, want)
	}
}

func TestComplete(t *testing.T) {
	var body []byte
	server := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		if r.URL.Path != "/chat/completions" || r.Header.Get("Authorization") != "Bearer key" {
			t.Errorf("wrong request: %s %v", r.URL.Path, r.Header)
		}
		body, _ = io.ReadAll(r.Body)
		w.Write([]byte(answer))
	}))
	defer server.Close()

	client := New(llm.Config{Model: "gpt-5", APIKey: "key", BaseURL: server.URL})
	response, err := client.Complete(context.Background(), conversation)
	if err != nil {
		t.Fatal(err)
	}
	sameJSON(t, body, wantRequest)

	want := llm.Response{
		Message: llm.Message{Role: llm.RoleAssistant, Text: "Now I change it.", ToolCalls: []llm.ToolCall{
			{ID: "call_3", Name: "apply_patch", Arguments: json.RawMessage(`{"edits":[]}`)},
			{ID: "call_4", Name: "git_status", Arguments: json.RawMessage(`{}`)},
		}},
		StopReason: llm.StopToolUse,
		Usage:      llm.Usage{InputTokens: 1250, CachedTokens: 1000, OutputTokens: 40},
	}
	if !reflect.DeepEqual(response, want) {
		t.Errorf("got %+v\nwant %+v", response, want)
	}
}

func TestRefusal(t *testing.T) {
	var answer response
	json.Unmarshal([]byte(`{"choices":[{"finish_reason":"stop","message":{"content":null,"refusal":"I can't help with that."}}]}`), &answer)
	got, err := fromResponse(answer)
	if err != nil || got.StopReason != llm.StopRefusal || got.Message.Text != "I can't help with that." {
		t.Errorf("got %+v %v", got, err)
	}
}

func TestStopReasons(t *testing.T) {
	for reason, want := range map[string]llm.StopReason{
		"stop": llm.StopEnd, "tool_calls": llm.StopToolUse, "length": llm.StopMaxTokens, "content_filter": llm.StopRefusal,
	} {
		var answer response
		json.Unmarshal([]byte(`{"choices":[{"finish_reason":"`+reason+`","message":{}}]}`), &answer)
		if got, _ := fromResponse(answer); got.StopReason != want {
			t.Errorf("%s: got %s, want %s", reason, got.StopReason, want)
		}
	}
	if _, err := fromResponse(response{}); err == nil {
		t.Error("an answer without choices must be an error")
	}
}
