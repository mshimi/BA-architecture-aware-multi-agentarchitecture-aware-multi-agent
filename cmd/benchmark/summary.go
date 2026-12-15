package main

import (
	"fmt"
	"os"
	"path/filepath"

	"multi_agent/internal/telemetry"
)

// summaryOfSeries prints, per problem, how many runs of each task text and
// condition were solved, why the others were not, the medians of cost and
// time, and what the hidden tests reported. Superseded records are left
// out; pilot records (series "<name>_pilot") only count with pilots. The
// selected records must be one series unless mixed.
func summaryOfSeries(runs, series string, pilots, mixed bool, out string) error {
	records, err := telemetry.ReadJSONLines(filepath.Join(runs, "telemetry.jsonl"))
	if err != nil {
		return err
	}
	var selected []telemetry.TaskRecord
	for _, record := range records {
		if record.Superseded == "" && (record.Setup.Series == series || (pilots && record.Setup.Series == series+"_pilot")) {
			selected = append(selected, record)
		}
	}
	if len(selected) == 0 {
		return fmt.Errorf("no record of series %s in %s", series, runs)
	}
	if err := telemetry.CheckSeries(selected); err != nil && !mixed {
		return fmt.Errorf("not one series: %w (use -mixed to sum up anyway)", err)
	}
	text := fmt.Sprintf("# Series %s: %d runs\n\n", series, len(selected)) + telemetry.CellMarkdown(telemetry.Cells(records, series, pilots))
	if out == "" {
		fmt.Print(text)
		return nil
	}
	return os.WriteFile(out, []byte(text), 0o644)
}
