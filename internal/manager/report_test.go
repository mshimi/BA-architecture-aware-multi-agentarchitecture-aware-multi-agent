package manager

import (
	"slices"
	"testing"

	"multi_agent/internal/agents"
)

func TestPlannedFiles(t *testing.T) {
	report := Report{Plans: []PlanResponse{
		{Tasks: []PlannedTask{{ID: "T1", Facts: agents.Facts{Files: []agents.FileFact{
			{Path: "src/A.java", Role: agents.FileEdit},
			{Path: "src/B.java", Role: agents.FileMove, To: "src/api/B.java"},
		}}}, {ID: "T2"}}},
		{Tasks: []PlannedTask{{ID: "R1", Facts: agents.Facts{Files: []agents.FileFact{{Path: "src/C.java", Role: agents.FileNew}}}}}},
	}}
	want := []string{"src/A.java", "src/B.java", "src/api/B.java", "src/C.java"}
	if got := report.PlannedFiles(); !slices.Equal(got, want) {
		t.Errorf("got %v, want %v", got, want)
	}
	if got := (Report{}).PlannedFiles(); got != nil {
		t.Errorf("no plan, no files: %v", got)
	}
}
