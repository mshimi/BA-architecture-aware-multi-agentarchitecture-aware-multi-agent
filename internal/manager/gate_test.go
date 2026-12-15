package manager

import (
	"context"
	"slices"
	"strings"
	"testing"

	"multi_agent/internal/agents"
	"multi_agent/internal/tools"
)

func TestGateToolSet(t *testing.T) {
	has := func(role agents.Role, capability tools.Capability) bool {
		return slices.Contains(role.Capabilities, capability)
	}
	architecture := tools.CapabilityArchitecture

	gated := RolesFor(ModeManagerIntelligence, true, agents.Coder, agents.Tester)
	coder, tester := gated[0], gated[1]
	if !has(coder, architecture) || has(coder, riCapability) || !has(coder, tools.CapabilityWrite) || !has(coder, tools.CapabilityExecute) {
		t.Errorf("the gate's coder: %v", coder.Capabilities)
	}
	if has(tester, architecture) || has(tester, riCapability) {
		t.Errorf("the gate's tester: %v", tester.Capabilities)
	}
	for _, mode := range []Mode{ModeBaseline, ModeManagerIntelligence} {
		for _, role := range RolesFor(mode, false, agents.Coder, agents.Tester) {
			if has(role, architecture) {
				t.Errorf("%s in %s without the gate has the architecture check", role.Name, mode)
			}
		}
	}
	for _, role := range RolesFor(ModeRepositoryIntelligence, false, agents.Coder, agents.Tester) {
		if !has(role, architecture) || !has(role, riCapability) {
			t.Errorf("%s in repository_intelligence: %v", role.Name, role.Capabilities)
		}
	}
}

func TestGateOnlyWithRIManager(t *testing.T) {
	config := DefaultConfig
	config.Mode, config.Gate = ModeBaseline, true
	roles := RolesFor(ModeBaseline, true, agents.Coder, agents.Tester)
	report := New(&fakeRunner{}, &fakeExecutor{roles: roles}, config).Handle(context.Background(), UserTask{Description: "x"})
	if report.Status != StatusFailed || report.Problem != "the gate is a condition of ri_manager only" {
		t.Errorf("got %s %q", report.Status, report.Problem)
	}
	// ri_manager without the gate, but a coder that has the architecture check, mixes the conditions.
	config.Mode, config.Gate = ModeManagerIntelligence, false
	mixed := New(&fakeRunner{}, &fakeExecutor{roles: RolesFor(ModeManagerIntelligence, true, agents.Coder, agents.Tester)}, config).
		Handle(context.Background(), UserTask{Description: "x"})
	if mixed.Status != StatusFailed || !strings.Contains(mixed.Problem, "has the architecture check in mode ri_manager without the gate") {
		t.Errorf("got %s %q", mixed.Status, mixed.Problem)
	}
}
