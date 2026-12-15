package tools

import (
	"context"
	"encoding/json"
	"strings"
	"testing"
)

// echoTool is a tool for tests: it returns its "text" argument, and says
// it read a file when asked to.
type echoTool struct {
	name       string
	capability Capability
}

func (e echoTool) Name() string           { return e.name }
func (e echoTool) Description() string    { return "Returns the text." }
func (e echoTool) Capability() Capability { return e.capability }
func (e echoTool) Schema() Schema {
	return Object(map[string]Schema{"text": String("The text."), "file": String("A file to count as read.")}, "text")
}

func (e echoTool) Call(ctx context.Context, args json.RawMessage) Result {
	var input struct {
		Text string `json:"text"`
		File string `json:"file"`
	}
	if message, ok := DecodeArguments(args, &input); !ok {
		return ErrorResult(message)
	}
	result := Result{Content: input.Text}
	if input.File != "" {
		result.Reads = []FileRead{{Path: input.File, Lines: 10}}
	}
	return result
}

func TestCatalogDefinitionsByCapability(t *testing.T) {
	catalog := NewCatalog(echoTool{"b_tool", CapabilityRead}, echoTool{"a_tool", CapabilityRepositoryIntelligence})

	all := catalog.Definitions()
	if len(all) != 2 || all[0].Name != "a_tool" || all[1].Name != "b_tool" {
		t.Fatalf("definitions = %+v, want a_tool and b_tool, sorted", all)
	}
	read := catalog.Definitions(CapabilityRead)
	if len(read) != 1 || read[0].Name != "b_tool" {
		t.Fatalf("read definitions = %+v, want only b_tool", read)
	}

	// The schema is plain JSON Schema.
	data, _ := json.Marshal(read[0].InputSchema)
	want := `{"type":"object","properties":{"file":{"type":"string","description":"A file to count as read."},"text":{"type":"string","description":"The text."}},"required":["text"],"additionalProperties":false}`
	if string(data) != want {
		t.Errorf("schema = %s\nwant      %s", data, want)
	}
}

func TestCatalogCall(t *testing.T) {
	catalog := NewCatalog(echoTool{"echo", CapabilityRead}, echoTool{"ri", CapabilityRepositoryIntelligence})
	ctx := context.Background()

	if result := catalog.Call(ctx, "echo", json.RawMessage(`{"text":"hi"}`)); result.IsError || result.Content != "hi" {
		t.Errorf("echo = %+v", result)
	}
	if result := catalog.Call(ctx, "missing", nil); !result.IsError || !strings.Contains(result.Content, "echo, ri") {
		t.Errorf("an unknown tool should be named with the existing ones: %+v", result)
	}
	if result := catalog.Call(ctx, "echo", json.RawMessage(`{"txt":"hi"}`)); !result.IsError || !strings.Contains(result.Content, "txt") {
		t.Errorf("an unknown argument should be an error that names it: %+v", result)
	}
	if result := catalog.Call(ctx, "ri", json.RawMessage(`{"text":"x"}`), CapabilityRead); !result.IsError {
		t.Errorf("a tool outside the role's capabilities should be refused: %+v", result)
	}
}

func TestCatalogCountsCallsAndReads(t *testing.T) {
	catalog := NewCatalog(echoTool{"read", CapabilityRead})
	ctx := context.Background()
	catalog.Call(ctx, "read", json.RawMessage(`{"text":"a","file":"src/A.java"}`))
	catalog.Call(ctx, "read", json.RawMessage(`{"text":"b","file":"src/B.java"}`))
	catalog.Call(ctx, "read", json.RawMessage(`{"text":"a","file":"src/A.java"}`))
	catalog.Call(ctx, "read", json.RawMessage(`{"bad":1}`))

	stats := catalog.Stats()
	if stats.Calls["read"] != 4 || stats.TotalCalls != 4 || stats.Errors["read"] != 1 {
		t.Errorf("calls = %+v, errors = %+v", stats.Calls, stats.Errors)
	}
	if stats.FileReads != 3 || stats.UniqueFiles != 2 || stats.DuplicateReads != 1 || stats.LinesRead != 30 {
		t.Errorf("reads = %d, unique = %d, duplicates = %d, lines = %d; want 3, 2, 1, 30",
			stats.FileReads, stats.UniqueFiles, stats.DuplicateReads, stats.LinesRead)
	}
	if strings.Join(stats.Files, " ") != "src/A.java src/B.java" {
		t.Errorf("files = %v", stats.Files)
	}
}
