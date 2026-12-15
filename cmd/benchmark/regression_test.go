package main

import (
	"strings"
	"testing"
	"time"

	"multi_agent/internal/evaluation"
	"multi_agent/internal/telemetry"
)

func TestRegressionPassed(t *testing.T) {
	good := telemetry.TaskRecord{Status: "done", Quality: &evaluation.Quality{HiddenTests: []string{"X"}, HiddenTestsRun: 3}}
	if !regressionPassed(&good) {
		t.Error("done, hidden tests green, one plan: passed")
	}
	for name, change := range map[string]func(*telemetry.TaskRecord){
		"failed":               func(r *telemetry.TaskRecord) { r.Status = "failed" },
		"a hidden test failed": func(r *telemetry.TaskRecord) { r.Quality.HiddenTestsFailed = 1 },
		"no hidden test ran":   func(r *telemetry.TaskRecord) { r.Quality.HiddenTestsRun = 0 },
		"a repair":             func(r *telemetry.TaskRecord) { r.RepairRounds = 1 },
		"not evaluated":        func(r *telemetry.TaskRecord) { r.Quality = nil },
	} {
		record := good
		quality := *good.Quality
		record.Quality = &quality
		change(&record)
		if regressionPassed(&record) {
			t.Errorf("%s: must not pass", name)
		}
	}
	if regressionPassed(nil) {
		t.Error("no record: not passed")
	}
}

func TestRegressionReport(t *testing.T) {
	record := telemetry.TaskRecord{Status: "done", Steps: 21, Setup: telemetry.Setup{TaskSetHash: strings.Repeat("c", 64)}}
	rows := []regressionRow{
		{Cell: regressionCells[0], Mode: "baseline", Tries: 1, Passed: true, Record: &record},
		{Cell: regressionCells[2], Mode: "ri_manager", Tries: 2, Problem: "prepare: no clone"},
	}
	report := regressionReport(regressionOptions{Model: "m", Effort: "medium", Modes: []string{"baseline", "ri_manager"}}, rows, time.Now())
	for _, want := range []string{"| C2 | task | baseline | passed | 1 | done | 0 | 21 |", "`cccccccccccc` |",
		"| M2 | task_ticket | ri_manager | failed | 2 | prepare: no clone |", "1 of 2 cells passed."} {
		if !strings.Contains(report, want) {
			t.Errorf("missing %q in:\n%s", want, report)
		}
	}
}
