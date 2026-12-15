package main

import (
	"testing"

	"multi_agent/internal/telemetry"
	"multi_agent/internal/tools/toolset"
)

// TestTelemetryCountsToolsTheCatalogHas: the telemetry counts the
// exploration by tool name without importing the tool adapters, so the
// names it uses must be the ones the toolset registers.
func TestTelemetryCountsToolsTheCatalogHas(t *testing.T) {
	names := map[string]bool{}
	for _, definition := range toolset.Definitions() {
		names[definition.Name] = true
	}
	for _, name := range []string{telemetry.SearchTool, telemetry.ReadTool, telemetry.ListTool} {
		if !names[name] {
			t.Errorf("the telemetry counts %q, which the toolset does not have", name)
		}
	}
}
