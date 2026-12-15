package telemetry

import (
	"encoding/json"
	"strings"
	"testing"

	"multi_agent/internal/evaluation"
)

func zRecord(id, task, condition string, solved *bool, labels ...string) TaskRecord {
	quality := &evaluation.Quality{Properties: map[string]string{"P1": "pass"}, Solved: solved, Labels: labels,
		Reports: map[string]json.RawMessage{"R1": json.RawMessage(`{"direction":"original"}`)}}
	return TaskRecord{TaskID: id, Condition: condition, Mode: strings.TrimSuffix(condition, "+gate"), Seconds: 100,
		Tokens: Tokens{Input: 1000, Cached: 500, Output: 100}, Setup: Setup{Series: "v2.7_Z", Task: task}, Quality: quality}
}

func yes() *bool { v := true; return &v }
func no() *bool  { v := false; return &v }

func TestCells(t *testing.T) {
	records := []TaskRecord{
		zRecord("1", "Z1A", "baseline", yes()),
		zRecord("2", "Z1A", "baseline", no(), "cycle remains", "behaviour lost"),
		zRecord("3", "Z1A", "baseline", nil),
		zRecord("4", "Z1A", "ri_manager+gate", yes()),
		zRecord("5", "Z1B", "ri_manager", yes()),
	}
	records[1].Seconds, records[2].Seconds = 300, 200
	superseded := zRecord("6", "Z1A", "baseline", no())
	superseded.Superseded = "7"
	pilot := zRecord("7", "Z1A", "baseline", yes())
	pilot.Setup.Series = "v2.7_Z_pilot"
	pilot.Quality.Reports["R2"] = json.RawMessage(`{"context_started":true,"figures_observed":{"reviewCount":3}}`)
	records = append(records, superseded, pilot)

	cells := Cells(records, "v2.7_Z", false)
	if len(cells) != 3 || cells[0].Task != "Z1A" || cells[0].Condition != "baseline" || cells[1].Condition != "ri_manager+gate" || cells[2].Task != "Z1B" {
		t.Fatalf("cells: %+v", cells)
	}
	baseline := cells[0]
	if baseline.Runs != 3 || baseline.Solved != 1 || baseline.NotSolved != 1 || baseline.Undecided != 1 || baseline.Adjudicated[0] != "3" {
		t.Errorf("baseline: %+v", baseline)
	}
	if baseline.Labels["cycle remains"] != 1 || baseline.Labels["behaviour lost"] != 1 || baseline.Direction["original"] != 3 || baseline.Figures != 0 {
		t.Errorf("labels and reports: %+v", baseline)
	}
	if baseline.MedianSeconds != 200 || baseline.MedianWeighted != weighted(Tokens{Input: 1000, Cached: 500, Output: 100}) {
		t.Errorf("medians: %v %v", baseline.MedianSeconds, baseline.MedianWeighted)
	}

	withPilots := Cells(records, "v2.7_Z", true)
	if withPilots[0].Runs != 4 || withPilots[0].Figures != 1 {
		t.Errorf("with pilots: %+v", withPilots[0])
	}

	// A record without properties is solved by Success.
	plain := TaskRecord{TaskID: "8", Condition: "baseline", Success: true, Setup: Setup{Series: "v2.5", Task: "N1"}}
	if cells := Cells([]TaskRecord{plain}, "v2.5", false); len(cells) != 1 || cells[0].Solved != 1 {
		t.Errorf("plain: %+v", cells)
	}

	text := CellMarkdown(cells)
	for _, want := range []string{"## Z1", "| Task | baseline | ri_manager | ri_manager+gate |", "| Z1A solved | 1/3 | – | 1/1 |",
		"| Z1A cycle remains | 1 | – |  |", "| Z1A adjudicated | 3 | – |  |", "| Z1B solved | – | 1/1 | – |"} {
		if !strings.Contains(text, want) {
			t.Errorf("markdown misses %q:\n%s", want, text)
		}
	}
}

func TestMedian(t *testing.T) {
	if median(nil) != 0 || median([]float64{3}) != 3 || median([]float64{1, 3, 2}) != 2 || median([]float64{1, 2, 3, 4}) != 2.5 {
		t.Error("median")
	}
}
