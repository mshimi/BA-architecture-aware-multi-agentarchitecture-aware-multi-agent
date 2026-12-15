package telemetry

import (
	"fmt"
	"strings"
)

// ArchitectureTable compares the architecture checks per condition: how
// often the team checked the module rules and with what (the gate's
// static check or the architecture test), what the checks cost in time,
// how many violations the coders introduced and removed and how long they
// survived, and how the gate agreed with the project's architecture test.
// Old records have no checks; their condition shows "–".
func ArchitectureTable(records []TaskRecord) string {
	var text strings.Builder
	text.WriteString("| Condition | Tasks | Gate/query checks per task | Test checks per task | Check seconds per task | " +
		"Violations introduced | removed | Mean steps survived | Gate compared | False positives | Misses |\n")
	text.WriteString("|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|\n")
	for _, summary := range Summarize(records) {
		var tasks, checks, byGate, byTests, introduced, removed, compared, falsePositives, misses int
		var seconds float64
		var survived []int
		for _, record := range records {
			if conditionOf(record) != summary.Mode {
				continue
			}
			architecture := record.Architecture
			tasks++
			checks += architecture.ChecksSeen
			byGate += architecture.ChecksByGate
			byTests += architecture.ChecksByTests
			seconds += architecture.CheckSeconds
			introduced += architecture.ViolationsIntroduced
			removed += architecture.ViolationsRemoved
			survived = append(survived, architecture.StepsSurvived...)
			if architecture.GateCompared {
				compared++
				falsePositives += architecture.GateFalsePositives
				misses += architecture.GateMisses
			}
		}
		if checks == 0 && compared == 0 {
			fmt.Fprintf(&text, "| %s | %d | – | – | – | – | – | – | – | – | – |\n", summary.Mode, tasks)
			continue
		}
		meanSurvived := "–"
		if len(survived) > 0 {
			total := 0
			for _, steps := range survived {
				total += steps
			}
			meanSurvived = fmt.Sprintf("%.1f", float64(total)/float64(len(survived)))
		}
		fmt.Fprintf(&text, "| %s | %d | %.1f | %.1f | %.1f | %d | %d | %s | %d | %d | %d |\n", summary.Mode, tasks,
			float64(byGate)/float64(tasks), float64(byTests)/float64(tasks), seconds/float64(tasks),
			introduced, removed, meanSurvived, compared, falsePositives, misses)
	}
	return text.String()
}

// conditionOf is a record's condition; old records have the mode only.
func conditionOf(record TaskRecord) string {
	if record.Condition == "" {
		return record.Mode
	}
	return record.Condition
}
