package tools

import (
	"context"
	"encoding/json"
	"strings"
	"testing"
)

// lines is n lines of 100 bytes each.
func lines(n int) string {
	return strings.Repeat(strings.Repeat("x", 99)+"\n", n)
}

func TestCutAtLineHead(t *testing.T) {
	text := lines(300) // 30 000 bytes
	kept, leftOut := cut(text, Limit{MaxBytes: 20 * 1024, Keep: KeepHead})
	if len(kept) > 20*1024 || !strings.HasSuffix(kept, "\n") || len(kept)%100 != 0 || leftOut != len(text)-len(kept) {
		t.Errorf("kept %d bytes, left out %d", len(kept), leftOut)
	}
}

func TestCutAtLineTail(t *testing.T) {
	text := "first line\n" + lines(300)
	kept, leftOut := cut(text, Limit{MaxBytes: 20 * 1024, Keep: KeepTail})
	if len(kept) > 20*1024 || !strings.HasPrefix(kept, "xxx") || !strings.HasSuffix(text, kept) || leftOut != len(text)-len(kept) {
		t.Errorf("kept %d bytes from %q..., left out %d", len(kept), kept[:10], leftOut)
	}
	result := applyLimit(Result{Content: text}, Limit{MaxBytes: 20 * 1024, Keep: KeepTail})
	if !strings.HasPrefix(result.Content, "[the first 10 KB of the output were left out]\n") || !result.Truncated {
		t.Errorf("tail notice: %q", result.Content[:60])
	}
}

func TestCutKeepsALongSingleLine(t *testing.T) {
	text := strings.Repeat("y", 30000)
	if kept, leftOut := cut(text, Limit{MaxBytes: 20 * 1024}); kept != text || leftOut != 0 {
		t.Error("one long line is kept whole; the tools shorten lines themselves")
	}
}

// bigTool returns a large text; selfBounded says it bounds itself.
type bigTool struct {
	name        string
	size        int
	selfBounded bool
}

func (b bigTool) Name() string           { return b.name }
func (b bigTool) Description() string    { return "Returns a lot." }
func (b bigTool) Capability() Capability { return CapabilityRead }
func (b bigTool) Schema() Schema         { return Object(nil) }
func (b bigTool) Call(ctx context.Context, args json.RawMessage) Result {
	return Result{Content: lines(b.size / 100)}
}

type selfBoundedTool struct{ bigTool }

func (selfBoundedTool) Limit() Limit { return Limit{MaxBytes: 0} }

func TestCatalogAppliesLimit(t *testing.T) {
	catalog := NewCatalog(bigTool{name: "big", size: 100_000}, selfBoundedTool{bigTool{name: "self", size: 100_000}})
	result := catalog.Call(context.Background(), "big", json.RawMessage(`{}`))
	if !result.Truncated || len(result.Content) > 20*1024+200 || !strings.Contains(result.Content, "[cut: 78 KB more were left out — narrow the call to see the rest]") {
		t.Errorf("big: %d bytes, truncated %v, end %q", len(result.Content), result.Truncated, result.Content[len(result.Content)-80:])
	}
	if catalog.Stats().Truncated != 1 {
		t.Errorf("truncated results: %d", catalog.Stats().Truncated)
	}
	self := catalog.Call(context.Background(), "self", json.RawMessage(`{}`))
	if self.Truncated || len(self.Content) != 100_000 {
		t.Errorf("a tool that bounds itself is not cut: %d bytes", len(self.Content))
	}
	if limits := catalog.Limits(); limits["big"] != DefaultLimit || limits["self"].MaxBytes != 0 {
		t.Errorf("limits: %+v", limits)
	}
	if capability, found := catalog.Capability("big"); !found || capability != CapabilityRead {
		t.Errorf("capability: %s %v", capability, found)
	}
}
