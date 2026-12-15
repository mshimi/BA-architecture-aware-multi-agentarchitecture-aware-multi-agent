package taskcontext

import (
	"strings"
	"testing"

	ri "multi_agent/internal/repositoryintelligence"
)

// TestRenderWritesACycleWithoutATarget: a cycle has no single target, so
// its line names the source and the message only, as the gate's line does
// ("cycle: order: …", not "cycle: order → : …").
func TestRenderWritesACycleWithoutATarget(t *testing.T) {
	context := TaskContext{Violations: []ri.Violation{
		{Kind: "cycle", Source: "order", Message: "cycle between modules order, payment, e.g. order -> payment -> order"},
		{Kind: "internal_access", Source: "payment", Target: "order", Message: "module payment uses 1 internal type(s) of module order"},
	}}
	text := context.Render()
	if !strings.Contains(text, "- cycle: order: cycle between modules order, payment, e.g. order -> payment -> order\n") {
		t.Errorf("cycle line:\n%s", text)
	}
	if !strings.Contains(text, "- internal_access: payment → order: module payment uses 1 internal type(s) of module order\n") {
		t.Errorf("rule line:\n%s", text)
	}
}
