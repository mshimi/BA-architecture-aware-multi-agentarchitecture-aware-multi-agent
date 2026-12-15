package telemetry

import (
	"path/filepath"
	"testing"
)

func TestMarkSuperseded(t *testing.T) {
	path := filepath.Join(t.TempDir(), "telemetry.jsonl")
	sink := JSONLines{Path: path}
	for _, id := range []string{"20261030-100000", "20261030-110000"} {
		if err := sink.Record(TaskRecord{TaskID: id, Mode: "baseline"}); err != nil {
			t.Fatal(err)
		}
	}
	if err := MarkSuperseded(path, "20261030-100000", "20261031-090000"); err != nil {
		t.Fatal(err)
	}
	records, err := ReadJSONLines(path)
	if err != nil || len(records) != 2 {
		t.Fatalf("records %d, err %v", len(records), err)
	}
	if records[0].TaskID != "20261030-100000" || records[0].Superseded != "20261031-090000" || records[1].Superseded != "" {
		t.Errorf("records: %+v", records)
	}
	if err := MarkSuperseded(path, "missing", "x"); err == nil {
		t.Error("an unknown record is an error")
	}
}
