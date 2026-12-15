package telemetry

import (
	"encoding/json"
	"fmt"
	"os"
	"strings"
)

// MarkSuperseded sets Superseded on the record with oldID and writes the
// file back, order kept. It is the one place that rewrites telemetry.jsonl,
// and it is done between runs, never while a run appends.
func MarkSuperseded(path, oldID, newID string) error {
	records, err := ReadJSONLines(path)
	if err != nil {
		return err
	}
	found := false
	var lines []string
	for _, record := range records {
		if record.TaskID == oldID {
			record.Superseded = newID
			found = true
		}
		line, err := json.Marshal(record)
		if err != nil {
			return err
		}
		lines = append(lines, string(line))
	}
	if !found {
		return fmt.Errorf("no record %s in %s", oldID, path)
	}
	return os.WriteFile(path, []byte(strings.Join(lines, "\n")+"\n"), 0o644)
}
