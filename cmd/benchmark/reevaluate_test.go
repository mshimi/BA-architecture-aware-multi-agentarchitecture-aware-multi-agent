package main

import (
	"testing"

	"multi_agent/internal/evaluation"
	"multi_agent/internal/telemetry"
)

func TestCopyForReEvaluation(t *testing.T) {
	old := telemetry.TaskRecord{TaskID: "20261030-100000", Status: "done", Success: false, Seconds: 180,
		Tokens: telemetry.Tokens{Total: 1000}, Superseded: "stale",
		Quality: &evaluation.Quality{BuildOK: true, TestsFailed: 1, PlannedFiles: 3, UnplannedEdits: []string{"a"}}}
	fresh := copyForReEvaluation(old, evaluation.Quality{BuildOK: true, HiddenTests: []string{"X"}, HiddenTestsRun: 2}, "20261031-090000")
	if fresh.TaskID != "20261031-090000" || fresh.ReEvaluates != "20261030-100000" || fresh.Superseded != "" {
		t.Errorf("ids: %+v", fresh)
	}
	if fresh.Seconds != 180 || fresh.Tokens.Total != 1000 {
		t.Error("the old run's time and tokens stay")
	}
	if fresh.Quality.PlannedFiles != 3 || len(fresh.Quality.UnplannedEdits) != 1 || fresh.Quality.TestsFailed != 0 {
		t.Errorf("quality: %+v", fresh.Quality)
	}
	if !fresh.Success {
		t.Error("the new evaluation passed, so the run is a success now")
	}
	if got := findRecordID(t); got != "" {
		t.Error(got)
	}
}

func findRecordID(t *testing.T) string {
	records := []telemetry.TaskRecord{{TaskID: "a"}, {TaskID: "b"}}
	if record, err := findRecord(records, "b"); err != nil || record.TaskID != "b" {
		return "findRecord did not find b"
	}
	if _, err := findRecord(records, "c"); err == nil {
		return "findRecord found c"
	}
	return ""
}
