package agents

import (
	"context"
	"encoding/json"
	"testing"

	"multi_agent/internal/tools"
)

// upperTool answers with its argument in capitals.
type upperTool struct{}

func (upperTool) Name() string                 { return "upper" }
func (upperTool) Description() string          { return "Writes a text in capitals." }
func (upperTool) Capability() tools.Capability { return tools.CapabilityRead }
func (upperTool) Schema() tools.Schema {
	return tools.Object(map[string]tools.Schema{"text": tools.String("The text.")}, "text")
}
func (upperTool) Call(ctx context.Context, args json.RawMessage) tools.Result {
	var input struct {
		Text string `json:"text"`
	}
	if message, ok := tools.DecodeArguments(args, &input); !ok {
		return tools.ErrorResult(message)
	}
	return tools.Result{Content: "UPPER " + input.Text}
}

func TestLLMTools(t *testing.T) {
	catalog := tools.NewCatalog(upperTool{})
	list := LLMTools(catalog.Definitions())
	if len(list) != 1 || list[0].Name != "upper" || list[0].Description != "Writes a text in capitals." {
		t.Fatalf("got %+v", list)
	}
	schema, _ := json.Marshal(list[0].InputSchema)
	want := `{"type":"object","properties":{"text":{"type":"string","description":"The text."}},"required":["text"],"additionalProperties":false}`
	if string(schema) != want {
		t.Errorf("schema:\n%s\nwant\n%s", schema, want)
	}
}
