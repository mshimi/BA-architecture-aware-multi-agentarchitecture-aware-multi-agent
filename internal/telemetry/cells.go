package telemetry

import (
	"encoding/json"
	"sort"
)

// Cell is one task text under one condition of a series: the runs that
// count (not superseded; pilots only when asked), how many were solved, why
// the others were not, the medians of cost and time, and what the hidden
// tests reported (R1 the dependency direction, R2 the diagnostic). It is
// the unit of the comparison the summary prints.
type Cell struct {
	Task      string
	Condition string

	Runs      int
	Solved    int
	NotSolved int
	Undecided int // Solved is nil: adjudication pending

	Labels map[string]int // why a run is not solved; a run may carry several

	MedianWeighted float64 // cost-weighted tokens (CostWeights)
	MedianSeconds  float64

	Direction   map[string]int // R1: "original", "flipped", "mixed"
	Figures     int            // R2: runs whose diagnostic observed non-zero figures
	Adjudicated []string       // the undecided runs' ids
}

// Cells groups the records of a series into cells, sorted by task and then
// by condition (the baseline first). A record of a task with properties is
// solved by its verdict (Quality.Solved); any other record by Success.
func Cells(records []TaskRecord, series string, pilots bool) []Cell {
	byKey := map[string]*Cell{}
	weighted := map[string][]float64{}
	seconds := map[string][]float64{}
	for _, record := range records {
		if !inSeries(record, series, pilots) {
			continue
		}
		key := record.Setup.Task + "|" + conditionOf(record)
		cell, found := byKey[key]
		if !found {
			cell = &Cell{Task: record.Setup.Task, Condition: conditionOf(record), Labels: map[string]int{}, Direction: map[string]int{}}
			byKey[key] = cell
		}
		cell.Runs++
		weighted[key] = append(weighted[key], weightedOf(record))
		seconds[key] = append(seconds[key], record.Seconds)
		switch solved := solvedOf(record); {
		case solved == nil:
			cell.Undecided++
			cell.Adjudicated = append(cell.Adjudicated, record.TaskID)
		case *solved:
			cell.Solved++
		default:
			cell.NotSolved++
		}
		if record.Quality != nil {
			for _, label := range record.Quality.Labels {
				cell.Labels[label]++
			}
			if direction := reportField(record.Quality.Reports, "R1", "direction"); direction != "" {
				cell.Direction[direction]++
			}
			if figuresObserved(record.Quality.Reports) {
				cell.Figures++
			}
		}
	}

	var cells []Cell
	for key, cell := range byKey {
		cell.MedianWeighted = median(weighted[key])
		cell.MedianSeconds = median(seconds[key])
		cells = append(cells, *cell)
	}
	sort.Slice(cells, func(a, b int) bool {
		if cells[a].Task != cells[b].Task {
			return cells[a].Task < cells[b].Task
		}
		return conditionRank(cells[a].Condition) < conditionRank(cells[b].Condition)
	})
	return cells
}

// inSeries says whether a record counts: its series is the one asked for
// (or its pilot series, when pilots count) and it was not superseded.
func inSeries(record TaskRecord, series string, pilots bool) bool {
	if record.Superseded != "" {
		return false
	}
	return record.Setup.Series == series || (pilots && record.Setup.Series == series+"_pilot")
}

// solvedOf is the run's verdict: Quality.Solved for a task with
// properties, Success otherwise.
func solvedOf(record TaskRecord) *bool {
	if record.Quality != nil && record.Quality.Properties != nil {
		return record.Quality.Solved
	}
	success := record.Success
	return &success
}

func weightedOf(record TaskRecord) float64 {
	return weighted(record.Tokens)
}

// reportField reads one string field of a report's data, e.g. R1's
// "direction"; "" when the report or the field is missing.
func reportField(reports map[string]json.RawMessage, name, field string) string {
	data, found := reports[name]
	if !found {
		return ""
	}
	var values map[string]any
	if json.Unmarshal(data, &values) != nil {
		return ""
	}
	value, _ := values[field].(string)
	return value
}

// figuresObserved says whether the R2 diagnostic observed a non-zero
// figure.
func figuresObserved(reports map[string]json.RawMessage) bool {
	data, found := reports["R2"]
	if !found {
		return false
	}
	var observation struct {
		Figures map[string]float64 `json:"figures_observed"`
	}
	if json.Unmarshal(data, &observation) != nil {
		return false
	}
	for _, value := range observation.Figures {
		if value != 0 {
			return true
		}
	}
	return false
}

// conditionRank orders the conditions as the tables show them.
func conditionRank(condition string) string {
	switch condition {
	case "baseline":
		return "0"
	case "ri_manager":
		return "1"
	case "ri_manager+gate":
		return "2"
	}
	return "3" + condition
}

// median of the values; 0 for none.
func median(values []float64) float64 {
	if len(values) == 0 {
		return 0
	}
	sorted := append([]float64(nil), values...)
	sort.Float64s(sorted)
	middle := len(sorted) / 2
	if len(sorted)%2 == 1 {
		return sorted[middle]
	}
	return (sorted[middle-1] + sorted[middle]) / 2
}
