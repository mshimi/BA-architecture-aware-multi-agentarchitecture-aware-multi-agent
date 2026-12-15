package trace

import (
	"context"
	"encoding/json"
	"os"
	"os/exec"
	"path/filepath"
	"strings"
	"sync"
	"testing"
	"time"

	"multi_agent/internal/agents"
	"multi_agent/internal/llm"
)

// Check that the Recorder is a tracer of the agent runtime.
var _ agents.Tracer = (*Recorder)(nil)

func TestRecordAndRead(t *testing.T) {
	recorder, err := New(t.TempDir())
	if err != nil {
		t.Fatal(err)
	}
	started := time.Date(2026, 10, 9, 12, 3, 5, 0, time.UTC)
	recorder.Record(Event{Kind: KindRunStarted, Data: map[string]any{"mode": "baseline"}})
	recorder.TaskStarted(agents.Task{ID: "T1", Role: agents.Role{Name: "coder"}},
		llm.Request{System: "Code.", Tools: []llm.Tool{{Name: "read_file"}, {Name: "finish"}},
			Messages: []llm.Message{{Role: llm.RoleUser, Text: "Task: rename it."}}})
	recorder.ModelCalled("T1", agents.Step{Number: 1, Started: started, Duration: 2 * time.Second, StopReason: llm.StopToolUse,
		Usage: llm.Usage{InputTokens: 100, OutputTokens: 20}, Text: "I read the file.",
		ToolCalls: []llm.ToolCall{{ID: "c1", Name: "read_file", Arguments: json.RawMessage(`{"path":"A.java"}`)}}})
	recorder.ToolCalled("T1", 1, llm.ToolCall{ID: "c1", Name: "read_file", Arguments: json.RawMessage(`{"path":"A.java"}`)},
		llm.ToolResult{CallID: "c1", Content: "class A {}"}, nil, time.Millisecond)
	recorder.TaskEnded("T1", agents.Outcome{TaskID: "T1", Status: agents.StatusFinished, Steps: 1})

	events, err := Read(recorder.Folder())
	if err != nil || recorder.Err() != nil {
		t.Fatal(err, recorder.Err())
	}
	var kinds []string
	for i, event := range events {
		kinds = append(kinds, event.Kind)
		if event.Seq != i+1 || event.Time.IsZero() {
			t.Errorf("event %d: seq %d, time %v", i, event.Seq, event.Time)
		}
	}
	want := "run_started task_started model_call tool_call task_ended"
	if strings.Join(kinds, " ") != want {
		t.Errorf("kinds = %v, want %s", kinds, want)
	}
	start, call, tool := events[1], events[2], events[3]
	if start.System != "Code." || strings.Join(start.Tools, ",") != "read_file,finish" || start.Message != "Task: rename it." {
		t.Errorf("task start = %+v", start)
	}
	if !call.Time.Equal(started) || call.Seconds != 2 || call.Usage.InputTokens != 100 || call.ToolCalls[0].Name != "read_file" {
		t.Errorf("model call = %+v", call)
	}
	if tool.Tool != "read_file" || string(tool.Arguments) != `{"path":"A.java"}` || tool.Result != "class A {}" {
		t.Errorf("tool call = %+v", tool)
	}
}

func TestRecordFromSeveralGoroutines(t *testing.T) {
	recorder, err := New(t.TempDir())
	if err != nil {
		t.Fatal(err)
	}
	var wait sync.WaitGroup
	for i := 0; i < 20; i++ {
		wait.Add(1)
		go func() {
			defer wait.Done()
			recorder.Record(Event{Kind: KindTaskState, Text: strings.Repeat("x", 5000)})
		}()
	}
	wait.Wait()
	events, err := Read(recorder.Folder())
	if err != nil || len(events) != 20 {
		t.Fatalf("%d events, %v: every line must stay whole", len(events), err)
	}
}

func TestExchangeSavesTheRawFiles(t *testing.T) {
	recorder, err := New(t.TempDir())
	if err != nil {
		t.Fatal(err)
	}
	recorder.Exchange(llm.Exchange{Provider: "anthropic", Task: "T1", Attempt: 1, Status: 200,
		Request: []byte(`{"model":"m"}`), Response: []byte(`{"content":[]}`), Duration: time.Second})
	recorder.Exchange(llm.Exchange{Provider: "anthropic", Task: "repair-1", Attempt: 2, Status: 529, Error: "overloaded"})

	events, err := Read(recorder.Folder())
	if err != nil || len(events) != 2 {
		t.Fatal(len(events), err)
	}
	if strings.Join(events[0].Files, ",") != "raw/0001-T1-request.json,raw/0001-T1-response.json" || events[0].Status != "200" {
		t.Errorf("first exchange = %+v", events[0])
	}
	if events[1].Files[0] != "raw/0002-repair-1-request.json" || events[1].Reason != "overloaded" {
		t.Errorf("second exchange = %+v", events[1])
	}
	request, err := os.ReadFile(filepath.Join(recorder.Folder(), "raw", "0001-T1-request.json"))
	if err != nil || string(request) != `{"model":"m"}` {
		t.Errorf("raw request = %q, %v", request, err)
	}
}

func TestDiffShowsChangedAndNewFiles(t *testing.T) {
	project := t.TempDir()
	run := func(args ...string) {
		command := exec.Command("git", args...)
		command.Dir = project
		command.Env = append(os.Environ(), "GIT_AUTHOR_NAME=t", "GIT_AUTHOR_EMAIL=t@t", "GIT_COMMITTER_NAME=t", "GIT_COMMITTER_EMAIL=t@t")
		if output, err := command.CombinedOutput(); err != nil {
			t.Fatalf("git %v: %v\n%s", args, err, output)
		}
	}
	write := func(name, content string) {
		if err := os.WriteFile(filepath.Join(project, name), []byte(content), 0o644); err != nil {
			t.Fatal(err)
		}
	}
	run("init", "-q")
	write("A.java", "class A {}\n")
	write(".gitignore", "target/\n")
	run("add", "--all")
	run("commit", "-q", "-m", "start")

	write("A.java", "class A { int x; }\n")
	write("B.java", "class B {}\n")
	if err := os.MkdirAll(filepath.Join(project, "target"), 0o755); err != nil {
		t.Fatal(err)
	}
	write("target/A.class", "binary")

	patch, err := Diff(context.Background(), project)
	if err != nil {
		t.Fatal(err)
	}
	for _, want := range []string{"+class A { int x; }", "+class B {}", "b/B.java"} {
		if !strings.Contains(patch, want) {
			t.Errorf("the patch has no %q:\n%s", want, patch)
		}
	}
	if strings.Contains(patch, "A.class") {
		t.Error("ignored files must not be in the patch")
	}
}

func TestMarkdownTellsTheStory(t *testing.T) {
	events := []Event{
		{Kind: KindTaskStarted, Task: "plan", Role: "manager", Tools: []string{"ri_modules", "finish"}, System: "Plan.", Message: "Task: X"},
		{Kind: KindModelCall, Task: "plan", Step: 1, Seconds: 1.5, Usage: &llm.Usage{InputTokens: 10, OutputTokens: 2},
			Status: "tool_use", Text: "Let me look.", ToolCalls: []llm.ToolCall{{Name: "ri_modules", Arguments: json.RawMessage(`{}`)}}},
		{Kind: KindToolCall, Task: "plan", Step: 1, Tool: "ri_modules", Result: strings.TrimSuffix(strings.Repeat("line\n", 60), "\n")},
		{Kind: KindToolCall, Task: "plan", Step: 1, Tool: "finish", Result: "the result is not valid: a cycle", IsError: true},
		{Kind: KindRaw, Task: "plan", Files: []string{"raw/0001-plan-request.json", "raw/0001-plan-response.json"}, Status: "200"},
		{Kind: KindTaskEnded, Task: "plan", Status: "finished", Step: 1, Seconds: 3},
	}
	text := Markdown(events)
	for _, want := range []string{
		"plan (manager) starts", "**Tools:** ri_modules, finish", "plan step 1 · 1.5 s · 10 in (0 cached) / 2 out tokens",
		"> Let me look.", "calls **ri_modules**", "20 more lines in trace.jsonl", "**error** of **finish**",
		"raw/0001-plan-request.json", "**plan ended: finished**",
	} {
		if !strings.Contains(text, want) {
			t.Errorf("trace.md has no %q", want)
		}
	}
}
