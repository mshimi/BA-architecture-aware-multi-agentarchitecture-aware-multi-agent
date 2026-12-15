package agents

import (
	"context"
	"encoding/json"
	"strings"
	"testing"

	"multi_agent/internal/llm"
	"multi_agent/internal/tools"
)

// sizedTool returns as many KB as its argument asks for, in lines; with
// write set it is a write tool.
type sizedTool struct {
	name  string
	write bool
}

func (s sizedTool) Name() string        { return s.name }
func (s sizedTool) Description() string { return "Returns KB." }
func (s sizedTool) Capability() tools.Capability {
	if s.write {
		return tools.CapabilityWrite
	}
	return tools.CapabilityRead
}
func (s sizedTool) Schema() tools.Schema {
	return tools.Object(map[string]tools.Schema{"kb": tools.Integer("KB.", 1), "path": tools.String("A path.")})
}
func (s sizedTool) Call(ctx context.Context, args json.RawMessage) tools.Result {
	var input struct {
		KB   int    `json:"kb"`
		Path string `json:"path"`
	}
	json.Unmarshal(args, &input)
	return tools.Result{Content: strings.Repeat(strings.Repeat("r", 1023)+"\n", input.KB)}
}

var readerWriter = Role{
	Name:         "coder",
	Instructions: "Work.",
	Capabilities: []tools.Capability{tools.CapabilityRead, tools.CapabilityWrite},
	Result:       reader.Result,
}

func sizedRuntime(model llm.LLM) *Runtime {
	return New(model, tools.NewCatalog(sizedTool{name: "read"}, sizedTool{name: "patch", write: true}))
}

func TestStepWithholdsResults(t *testing.T) {
	var six []llm.ToolCall
	for i := 0; i < 6; i++ {
		six = append(six, call(string(rune('a'+i)), "read", `{"kb":15}`))
	}
	model := &scriptedLLM{responses: []llm.Response{
		calls(six...),
		calls(call("g", "read", `{"kb":15}`), call("h", "read", `{"kb":15}`), call("i", "read", `{"kb":15}`)),
		calls(call("j", "finish", `{"status":"done","summary":"x"}`)),
	}}
	outcome := sizedRuntime(model).Run(context.Background(), Task{ID: "T1", Role: readerWriter, Goal: "x", Budget: Budget{MaxSteps: 5}})
	results := model.requests[1].Messages[2].ToolResults
	withheld := 0
	for i, result := range results {
		if strings.HasPrefix(result.Content, "result of read (call") {
			withheld++
			if i < 3 {
				t.Errorf("result %d withheld; the first three fit into 48 KB", i+1)
			}
		}
	}
	if withheld != 3 || outcome.Tools.Withheld != 3 {
		t.Errorf("withheld %d, counted %d", withheld, outcome.Tools.Withheld)
	}
	// The next step asks for them again and gets them.
	for _, result := range model.requests[2].Messages[4].ToolResults {
		if strings.HasPrefix(result.Content, "result of") {
			t.Error("the re-asked results must be delivered")
		}
	}
	if outcome.Status != StatusFinished || outcome.Tools.FileReads != 0 || outcome.Tools.Characters > 6*16*1024 {
		t.Errorf("outcome %s, characters %d", outcome.Status, outcome.Tools.Characters)
	}
}

func TestWriteResultsAreNeverWithheld(t *testing.T) {
	model := &scriptedLLM{responses: []llm.Response{
		// 18 + 18 KB of reads, then 10 KB of a patch: 46 KB, and a read of 4 KB no longer fits.
		calls(call("a", "read", `{"kb":18}`), call("b", "read", `{"kb":18}`), call("c", "patch", `{"kb":10}`), call("d", "read", `{"kb":4}`)),
		calls(call("d", "finish", `{"status":"done","summary":"x"}`)),
	}}
	sizedRuntime(model).Run(context.Background(), Task{ID: "T1", Role: readerWriter, Goal: "x", Budget: Budget{MaxSteps: 5}})
	results := model.requests[1].Messages[2].ToolResults
	if strings.HasPrefix(results[2].Content, "result of") || len(results[2].Content) != 10*1024 {
		t.Errorf("the write result is delivered: %.60s", results[2].Content)
	}
	if !strings.HasPrefix(results[3].Content, "result of read (call 4") {
		t.Errorf("the read after a full step is withheld: %.60s", results[3].Content)
	}
}

func TestWithheldNoticeNamesTheCall(t *testing.T) {
	notice := withheldNotice(call("x", "search_code", `{"query": "ServiceType", "path": "src/test", "file_pattern": "*.java", "max_results": 200, "regex": false}`), 4, 18*1024)
	want := `result of search_code (call 4, {"query": "ServiceType", "path": "src/test", "file_pattern": "*.java", "max_resu...) withheld, 18 KB: ` +
		"the step's results are full; ask for it in its own step"
	if notice != want {
		t.Errorf("got  %s\nwant %s", notice, want)
	}
}

// failingRead is a read tool that fails, as a read_file of a missing file.
type failingRead struct{}

func (failingRead) Name() string                 { return "read_missing" }
func (failingRead) Description() string          { return "Fails." }
func (failingRead) Capability() tools.Capability { return tools.CapabilityRead }
func (failingRead) Schema() tools.Schema         { return tools.Object(nil) }
func (failingRead) Call(ctx context.Context, args json.RawMessage) tools.Result {
	return tools.ErrorResult("there is no file \"X.java\"")
}

// TestErrorResultsAreNeverWithheld: a failed read after a full step is a
// line or two; withholding it would make the model repeat the failed call.
func TestErrorResultsAreNeverWithheld(t *testing.T) {
	model := &scriptedLLM{responses: []llm.Response{
		calls(call("a", "read", `{"kb":18}`), call("b", "read", `{"kb":18}`), call("c", "read", `{"kb":18}`), call("d", "read_missing", `{}`)),
		calls(call("e", "finish", `{"status":"done","summary":"x"}`)),
	}}
	runtime := New(model, tools.NewCatalog(sizedTool{name: "read"}, failingRead{}))
	runtime.Run(context.Background(), Task{ID: "T1", Role: readerWriter, Goal: "x", Budget: Budget{MaxSteps: 5}})
	results := model.requests[1].Messages[2].ToolResults
	if !strings.HasPrefix(results[2].Content, "result of read (call 3") {
		t.Errorf("the third read is withheld: %.60s", results[2].Content)
	}
	if !results[3].IsError || results[3].Content != `there is no file "X.java"` {
		t.Errorf("the read's error is delivered, though the step is full: %+v", results[3])
	}
}
