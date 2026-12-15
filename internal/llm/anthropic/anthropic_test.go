package anthropic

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

// conversation has every kind of turn: text, an assistant message with a
// tool call, and the tool results (one failed) with a follow-up text.
var conversation = llm.Request{
	System: "You are the coder.",
	Tools: []llm.Tool{{
		Name:        "read_file",
		Description: "Reads a file.",
		InputSchema: map[string]any{"type": "object", "properties": map[string]any{"path": map[string]any{"type": "string"}}, "required": []string{"path"}},
	}},
	Messages: []llm.Message{
		{Role: llm.RoleUser, Text: "Fix the order service."},
		{Role: llm.RoleAssistant, Text: "I read it first.", ToolCalls: []llm.ToolCall{
			{ID: "toolu_1", Name: "read_file", Arguments: json.RawMessage(`{"path":"Order.java"}`)},
			{ID: "toolu_2", Name: "read_file", Arguments: json.RawMessage(`{"path":"../x"}`)},
		}},
		{Role: llm.RoleUser, Text: "Go on.", ToolResults: []llm.ToolResult{
			{CallID: "toolu_1", Content: "1\tclass Order {}"},
			{CallID: "toolu_2", Content: "the path is outside the project", IsError: true},
		}},
	},
}

const wantRequest = `{
  "model": "claude-sonnet-5",
  "max_tokens": 16000,
  "system": [{"type": "text", "text": "You are the coder.", "cache_control": {"type": "ephemeral"}}],
  "tools": [{"name": "read_file", "description": "Reads a file.",
             "input_schema": {"type": "object", "properties": {"path": {"type": "string"}}, "required": ["path"]}}],
  "messages": [
    {"role": "user", "content": [{"type": "text", "text": "Fix the order service."}]},
    {"role": "assistant", "content": [
      {"type": "text", "text": "I read it first."},
      {"type": "tool_use", "id": "toolu_1", "name": "read_file", "input": {"path": "Order.java"}},
      {"type": "tool_use", "id": "toolu_2", "name": "read_file", "input": {"path": "../x"}}]},
    {"role": "user", "content": [
      {"type": "tool_result", "tool_use_id": "toolu_1", "content": "1\tclass Order {}"},
      {"type": "tool_result", "tool_use_id": "toolu_2", "content": "the path is outside the project", "is_error": true},
      {"type": "text", "text": "Go on.", "cache_control": {"type": "ephemeral"}}]}
  ]
}`

const answer = `{
  "id": "msg_1", "type": "message", "role": "assistant", "model": "claude-sonnet-5",
  "content": [
    {"type": "text", "text": "Now I change it."},
    {"type": "tool_use", "id": "toolu_3", "name": "apply_patch", "input": {"edits": []}}
  ],
  "stop_reason": "tool_use",
  "usage": {"input_tokens": 50, "cache_creation_input_tokens": 200, "cache_read_input_tokens": 1000, "output_tokens": 40}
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
		if r.URL.Path != "/v1/messages" || r.Header.Get("x-api-key") != "key" || r.Header.Get("anthropic-version") != apiVersion {
			t.Errorf("wrong request: %s %v", r.URL.Path, r.Header)
		}
		body, _ = io.ReadAll(r.Body)
		w.Write([]byte(answer))
	}))
	defer server.Close()

	client := New(llm.Config{Model: "claude-sonnet-5", APIKey: "key", BaseURL: server.URL})
	response, err := client.Complete(context.Background(), conversation)
	if err != nil {
		t.Fatal(err)
	}
	sameJSON(t, body, wantRequest)

	want := llm.Response{
		Message: llm.Message{Role: llm.RoleAssistant, Text: "Now I change it.", ToolCalls: []llm.ToolCall{
			{ID: "toolu_3", Name: "apply_patch", Arguments: json.RawMessage(`{"edits": []}`)},
		}},
		StopReason: llm.StopToolUse,
		Usage:      llm.Usage{InputTokens: 1250, CachedTokens: 1000, OutputTokens: 40},
	}
	if !reflect.DeepEqual(response, want) {
		t.Errorf("got %+v\nwant %+v", response, want)
	}
}

func TestCompleteReportsAPIErrors(t *testing.T) {
	server := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		w.WriteHeader(http.StatusBadRequest)
		w.Write([]byte(`{"type":"error","error":{"type":"invalid_request_error","message":"max_tokens: too large"}}`))
	}))
	defer server.Close()

	_, err := New(llm.Config{Model: "m", BaseURL: server.URL}).Complete(context.Background(), conversation)
	apiError, ok := err.(*llm.APIError)
	if !ok || apiError.Status != 400 || apiError.Type != "invalid_request_error" || apiError.Message != "max_tokens: too large" {
		t.Errorf("got %v", err)
	}
}

func TestStopReasons(t *testing.T) {
	for reason, want := range map[string]llm.StopReason{
		"end_turn": llm.StopEnd, "stop_sequence": llm.StopEnd, "tool_use": llm.StopToolUse,
		"max_tokens": llm.StopMaxTokens, "refusal": llm.StopRefusal, "pause_turn": llm.StopOther,
	} {
		if got := fromResponse(response{StopReason: reason}).StopReason; got != want {
			t.Errorf("%s: got %s, want %s", reason, got, want)
		}
	}
}

func TestEmptyMessageIsRefused(t *testing.T) {
	_, err := New(llm.Config{Model: "m"}).toRequest(llm.Request{Messages: []llm.Message{{Role: llm.RoleUser}}})
	if err == nil {
		t.Error("an empty message must be refused before it is sent")
	}
}

// A thinking model (Claude Haiku 5.5) starts its answer with thinking
// blocks. They come back unchanged and first in the assistant turn of the
// next request; the effort is sent only when it is set.
func TestThinkingBlocksGoBackUnchanged(t *testing.T) {
	thinking := `{"type":"thinking","thinking":"","signature":"sig-abc=="}`
	redacted := `{"type":"redacted_thinking","data":"opaque"}`
	reply := `{"content": [` + thinking + `,` + redacted + `,
		{"type": "tool_use", "id": "toolu_9", "name": "read_file", "input": {"path": "A.java"}}],
		"stop_reason": "tool_use", "usage": {"input_tokens": 10, "output_tokens": 5}}`

	var requests []map[string]any
	server := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		body, _ := io.ReadAll(r.Body)
		var request map[string]any
		if err := json.Unmarshal(body, &request); err != nil {
			t.Fatal(err)
		}
		requests = append(requests, request)
		io.WriteString(w, reply)
	}))
	defer server.Close()
	client := New(llm.Config{Model: "claude-haiku-5-5", APIKey: "k", BaseURL: server.URL, Effort: "medium"})

	first := llm.Request{Messages: []llm.Message{{Role: llm.RoleUser, Text: "Read A."}}}
	response, err := client.Complete(context.Background(), first)
	if err != nil {
		t.Fatal(err)
	}
	if len(response.Message.Thinking) != 2 || string(response.Message.Thinking[0]) != thinking || string(response.Message.Thinking[1]) != redacted {
		t.Fatalf("thinking blocks: %q", response.Message.Thinking)
	}
	if len(response.Message.ToolCalls) != 1 || response.Message.Text != "" {
		t.Fatalf("message: %+v", response.Message)
	}

	second := llm.Request{Messages: []llm.Message{
		{Role: llm.RoleUser, Text: "Read A."},
		response.Message,
		{Role: llm.RoleUser, ToolResults: []llm.ToolResult{{CallID: "toolu_9", Content: "class A {}"}}},
	}}
	if _, err := client.Complete(context.Background(), second); err != nil {
		t.Fatal(err)
	}
	assistant := requests[1]["messages"].([]any)[1].(map[string]any)["content"].([]any)
	got, _ := json.Marshal(assistant)
	want := `[{"signature":"sig-abc==","thinking":"","type":"thinking"},{"data":"opaque","type":"redacted_thinking"},` +
		`{"id":"toolu_9","input":{"path":"A.java"},"name":"read_file","type":"tool_use"}]`
	if string(got) != want {
		t.Errorf("assistant turn sent back:\n got  %s\n want %s", got, want)
	}
	if effort := requests[0]["output_config"]; !reflect.DeepEqual(effort, map[string]any{"effort": "medium"}) {
		t.Errorf("output_config: %v", effort)
	}

	// Without an effort (Claude Haiku 4.5) nothing about thinking is sent.
	plain := New(llm.Config{Model: "claude-haiku-4-5-20251001", APIKey: "k", BaseURL: server.URL})
	if _, err := plain.Complete(context.Background(), first); err != nil {
		t.Fatal(err)
	}
	if _, found := requests[2]["output_config"]; found {
		t.Errorf("no output_config without an effort: %v", requests[2])
	}
}

// TestRequestEffortOverridesClient: the runtime routes the effort per
// role through the request; without one, the client's effort is sent.
func TestRequestEffortOverridesClient(t *testing.T) {
	var efforts []any
	server := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		body, _ := io.ReadAll(r.Body)
		var request map[string]any
		json.Unmarshal(body, &request)
		efforts = append(efforts, request["output_config"])
		io.WriteString(w, `{"content":[{"type":"text","text":"ok"}],"stop_reason":"end_turn","usage":{"input_tokens":1,"output_tokens":1}}`)
	}))
	defer server.Close()
	client := New(llm.Config{Model: "claude-haiku-5-5", APIKey: "k", BaseURL: server.URL, Effort: "medium"})
	for _, effort := range []string{"high", ""} {
		request := llm.Request{Messages: []llm.Message{{Role: llm.RoleUser, Text: "Hi."}}, Effort: effort}
		if _, err := client.Complete(context.Background(), request); err != nil {
			t.Fatal(err)
		}
	}
	if !reflect.DeepEqual(efforts[0], map[string]any{"effort": "high"}) || !reflect.DeepEqual(efforts[1], map[string]any{"effort": "medium"}) {
		t.Errorf("efforts sent: %v", efforts)
	}
}

// TestSameEffortSameBody: without the per-role flags the runtime sends the
// client's own effort with every request; the body must be byte for byte
// the one of a request without an effort of its own.
func TestSameEffortSameBody(t *testing.T) {
	var bodies [][]byte
	server := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		body, _ := io.ReadAll(r.Body)
		bodies = append(bodies, body)
		io.WriteString(w, `{"content":[{"type":"text","text":"ok"}],"stop_reason":"end_turn","usage":{"input_tokens":1,"output_tokens":1}}`)
	}))
	defer server.Close()
	client := New(llm.Config{Model: "claude-haiku-5-5", APIKey: "k", BaseURL: server.URL, Effort: "medium"})
	for _, effort := range []string{"", "medium"} {
		request := llm.Request{System: "S.", Messages: []llm.Message{{Role: llm.RoleUser, Text: "Hi."}}, Effort: effort}
		if _, err := client.Complete(context.Background(), request); err != nil {
			t.Fatal(err)
		}
	}
	if string(bodies[0]) != string(bodies[1]) {
		t.Errorf("bodies differ:\n%s\n%s", bodies[0], bodies[1])
	}
}
