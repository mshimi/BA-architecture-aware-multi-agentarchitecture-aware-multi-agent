package telemetry

import (
	"fmt"
	"sort"
	"strings"

	"multi_agent/internal/manager"
)

// Summary sums up the tasks of one condition of the experiment.
type Summary struct {
	Mode       string
	Tasks      int
	Successful int

	// Totals over all tasks of the condition, failed ones included: what
	// the condition cost to get its successes (research concept §17).
	Tokens         int
	InputTokens    int
	CachedTokens   int
	OutputTokens   int
	SearchCalls    int
	ReadCalls      int
	RIQueries      int
	DuplicateReads int
	LinesRead      int

	ExplorationReads int
	UnplannedEdits   int
	PlanRefusals     int
	Truncated        int
	Withheld         int
	QuestionRounds   int
	Arbitrated       int
	Escalated        int
	Steps            int
	RepairRounds     int
	ContextTokens    int
	Seconds          float64
}

// Summarize sums up the records per condition, the baseline first.
func Summarize(records []TaskRecord) []Summary {
	byMode := map[string]*Summary{}
	var modes []string
	for _, record := range records {
		// The unit of the comparison is the condition; old records have the mode only.
		name := conditionOf(record)
		summary, found := byMode[name]
		if !found {
			summary = &Summary{Mode: name}
			byMode[name] = summary
			modes = append(modes, name)
		}
		summary.Tasks++
		if record.Success {
			summary.Successful++
		}
		summary.Tokens += record.Tokens.Total
		summary.InputTokens += record.Tokens.Input
		summary.CachedTokens += record.Tokens.Cached
		summary.OutputTokens += record.Tokens.Output
		summary.SearchCalls += record.Exploration.SearchCalls
		summary.ReadCalls += record.Exploration.ReadCalls
		summary.RIQueries += record.Exploration.RIQueries
		summary.DuplicateReads += record.Exploration.DuplicateReads
		summary.LinesRead += record.Exploration.LinesRead
		summary.ExplorationReads += record.Exploration.ExplorationReads
		summary.PlanRefusals += record.PlanRefusals
		summary.QuestionRounds += record.QuestionRounds
		if record.Arbitrated {
			summary.Arbitrated++
		}
		if record.Escalated {
			summary.Escalated++
		}
		summary.Truncated += record.Exploration.Truncated
		summary.Withheld += record.Exploration.Withheld
		if record.Quality != nil {
			summary.UnplannedEdits += len(record.Quality.UnplannedEdits)
		}
		summary.Steps += record.Steps
		summary.RepairRounds += record.RepairRounds
		summary.ContextTokens += record.Context.Tokens
		summary.Seconds += record.Seconds
	}
	sort.Slice(modes, func(i, j int) bool {
		baseline := string(manager.ModeBaseline)
		if (modes[i] == baseline) != (modes[j] == baseline) {
			return modes[i] == baseline
		}
		return modes[i] < modes[j]
	})
	var list []Summary
	for _, mode := range modes {
		list = append(list, *byMode[mode])
	}
	return list
}

// Markdown writes the comparison of the conditions as a table, and one
// row per task below it.
func Markdown(summaries []Summary, records []TaskRecord) string {
	var text strings.Builder
	text.WriteString("| Measure |")
	for _, summary := range summaries {
		text.WriteString(" " + summary.Mode + " |")
	}
	text.WriteString("\n|---|")
	for range summaries {
		text.WriteString("---:|")
	}
	text.WriteString("\n")

	row := func(name string, value func(Summary) string) {
		text.WriteString("| " + name + " |")
		for _, summary := range summaries {
			text.WriteString(" " + value(summary) + " |")
		}
		text.WriteString("\n")
	}
	row("Tasks", func(s Summary) string { return fmt.Sprint(s.Tasks) })
	row("Successful", func(s Summary) string {
		return fmt.Sprintf("%d (%.0f%%)", s.Successful, 100*float64(s.Successful)/float64(s.Tasks))
	})
	row("**Tokens per successful task**", func(s Summary) string { return perSuccess(float64(s.Tokens), s, "%.0f") })
	row("Search calls per successful task", func(s Summary) string { return perSuccess(float64(s.SearchCalls), s, "%.1f") })
	row("Read calls per successful task", func(s Summary) string { return perSuccess(float64(s.ReadCalls), s, "%.1f") })
	row("Runtime per successful task (s)", func(s Summary) string { return perSuccess(s.Seconds, s, "%.0f") })
	row("Input tokens per task", func(s Summary) string { return perTask(float64(s.InputTokens), s, "%.0f") })
	row("of them cached", func(s Summary) string { return perTask(float64(s.CachedTokens), s, "%.0f") })
	row("Output tokens per task", func(s Summary) string { return perTask(float64(s.OutputTokens), s, "%.0f") })
	row("RI queries per task", func(s Summary) string { return perTask(float64(s.RIQueries), s, "%.1f") })
	row("Duplicate reads per task", func(s Summary) string { return perTask(float64(s.DuplicateReads), s, "%.1f") })
	row("Lines read per task", func(s Summary) string { return perTask(float64(s.LinesRead), s, "%.0f") })
	row("Exploration reads per task", func(s Summary) string { return perTask(float64(s.ExplorationReads), s, "%.1f") })
	row("Unplanned edits per task", func(s Summary) string { return perTask(float64(s.UnplannedEdits), s, "%.2f") })
	row("Plan refusals per task", func(s Summary) string { return perTask(float64(s.PlanRefusals), s, "%.2f") })
	row("Question rounds per task", func(s Summary) string { return perTask(float64(s.QuestionRounds), s, "%.2f") })
	row("Arbitrated tasks", func(s Summary) string { return fmt.Sprint(s.Arbitrated) })
	row("Escalated tasks", func(s Summary) string { return fmt.Sprint(s.Escalated) })
	row("Results cut / withheld per task", func(s Summary) string {
		return perTask(float64(s.Truncated), s, "%.1f") + " / " + perTask(float64(s.Withheld), s, "%.1f")
	})
	row("Model calls per task", func(s Summary) string { return perTask(float64(s.Steps), s, "%.1f") })
	row("Repair rounds per task", func(s Summary) string { return perTask(float64(s.RepairRounds), s, "%.2f") })
	row("Prepared context tokens per task", func(s Summary) string { return perTask(float64(s.ContextTokens), s, "%.0f") })

	text.WriteString("\n| Task | Mode | Status | Success | Tokens | Search | Read | RI | Build | Tests failed | Hidden failed | Architecture tests failed | New violations (RI) | Questions | Seconds |\n")
	text.WriteString("|---|---|---|---|---:|---:|---:|---:|---|---:|---:|---:|---:|---|---:|\n")
	for _, record := range records {
		build, failed, hidden, architecture, violations := "–", "–", "–", "–", "–"
		if record.Quality != nil {
			build = "failed"
			if record.Quality.BuildOK {
				build = "ok"
			}
			failed = fmt.Sprint(record.Quality.TestsFailed + record.Quality.TestErrors)
			if len(record.Quality.HiddenTests) > 0 {
				hidden = fmt.Sprintf("%d of %d", record.Quality.HiddenTestsFailed, record.Quality.HiddenTestsRun)
			}
			if record.Quality.ArchitectureTestsRun > 0 {
				architecture = fmt.Sprintf("%d of %d", record.Quality.ArchitectureTestsFailed, record.Quality.ArchitectureTestsRun)
			}
			violations = fmt.Sprint(len(record.Quality.NewViolations))
		}
		// Question rounds, and whether the arbiter answered: "1/arbitrated".
		questions := "–"
		if record.QuestionRounds > 0 {
			questions = fmt.Sprint(record.QuestionRounds)
			if record.Arbitrated {
				questions += "/arbitrated"
			}
		}
		fmt.Fprintf(&text, "| %s | %s | %s | %v | %d | %d | %d | %d | %s | %s | %s | %s | %s | %s | %.0f |\n",
			record.TaskID, record.Mode, record.Status, record.Success, record.Tokens.Total, record.Exploration.SearchCalls,
			record.Exploration.ReadCalls, record.Exploration.RIQueries, build, failed, hidden, architecture, violations, questions, record.Seconds)
	}
	return text.String()
}

// perSuccess divides a total by the successful tasks; "–" without any.
func perSuccess(total float64, s Summary, format string) string {
	if s.Successful == 0 {
		return "–"
	}
	return fmt.Sprintf(format, total/float64(s.Successful))
}

func perTask(total float64, s Summary, format string) string {
	if s.Tasks == 0 {
		return "–"
	}
	return fmt.Sprintf(format, total/float64(s.Tasks))
}
