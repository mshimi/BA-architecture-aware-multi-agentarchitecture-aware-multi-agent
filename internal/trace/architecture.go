package trace

import (
	"encoding/json"
	"fmt"
	"sort"
	"strings"

	"multi_agent/internal/agents"
)

// ArchitectureFileName is the audit trail of the architecture checks of a
// run, next to trace.md.
const ArchitectureFileName = "architecture.md"

// Older traces (before architecture_check events) are read by what they
// have: the tool that ran the tests, and the architecture test agentic-se
// counted by default when run_started names none.
const (
	legacyTestTool         = "run_tests"
	legacyArchitectureTest = "ModularityTests"
)

// ArchitectureMarkdown writes what the team saw about the module rules,
// and when (the audit trail, book ch. 9): the violations before the task,
// every check the agents saw (the gate after a write, an explicit
// architecture query, a test run with the architecture test), the
// evaluation, and a verdict. Traces of older versions have no
// architecture_check events; their test runs with the architecture test
// are read from the tool calls instead.
func ArchitectureMarkdown(events []Event) string {
	var text strings.Builder
	text.WriteString("# Architecture checks of a run\n\n")
	text.WriteString("What the team saw about the module rules, and when. \"Violations (RI)\" are the Repository Intelligence's " +
		"Spring Modulith analysis; the architecture tests are the project's own (e.g. ModularityTests).\n\n")
	text.WriteString("| when | agent | step | check | trigger | duration | result |\n|---|---|---|---|---|---|---|\n")

	started := runStarted(events)
	before := "–"
	if started.ViolationsBefore != nil {
		before = fmt.Sprintf("%d violations", len(started.ViolationsBefore))
	}
	fmt.Fprintf(&text, "| before the task | harness | – | violations (RI) | – | – | %s |\n", before)

	roles := map[string]string{} // task -> role, from the task_started events
	hasChecks := false
	for _, event := range events {
		if event.Kind == KindTaskStarted {
			roles[event.Task] = event.Role
		}
		if event.Kind == KindArchitectureCheck {
			hasChecks = true
		}
	}

	trail := newSurvival()
	for _, event := range events {
		at := event.Time.Format("15:04:05")
		switch {
		case event.Kind == KindArchitectureCheck:
			var check CheckData
			decode(event.Data, &check)
			fmt.Fprintf(&text, "| %s | %s %s | %d | %s | %s | %.1f s | %s |\n", at, event.Task, event.Role, event.Step,
				checkName(check.Kind, event.Tool, started.ArchitectureTests), triggerName(check.Kind, event.Tool), event.Seconds,
				trail.result(event.Task, event.Step, check))
		case !hasChecks && event.Kind == KindToolCall && event.Tool == legacyTestTool && namesArchitectureTest(event.Arguments, started.ArchitectureTests):
			// An older trace: the test run is the only architecture check it has.
			fmt.Fprintf(&text, "| %s | %s %s | %d | %s | – | %.1f s | %s |\n", at, event.Task, roles[event.Task], event.Step,
				event.Tool, event.Seconds, firstLine(event.Result))
		}
	}

	evaluation, evaluated := evaluationOf(events)
	if evaluated {
		fmt.Fprintf(&text, "| evaluation | harness | – | violations (RI), architecture tests | – | – | %s |\n", summary(evaluation))
	}
	fmt.Fprintf(&text, "| verdict | | | | | | %s |\n", verdict(evaluation, evaluated, trail, gateOf(events)))
	return text.String()
}

// runStarted reads the run_started event; an older trace without the
// architecture tests gets the default.
func runStarted(events []Event) RunStarted {
	var data RunStarted
	for _, event := range events {
		if event.Kind == KindRunStarted {
			decode(event.Data, &data)
		}
	}
	if len(data.ArchitectureTests) == 0 {
		data.ArchitectureTests = []string{legacyArchitectureTest}
	}
	return data
}

func evaluationOf(events []Event) (Evaluation, bool) {
	var data Evaluation
	found := false
	for _, event := range events {
		if event.Kind == KindEvaluation {
			decode(event.Data, &data)
			found = true
		}
	}
	return data, found
}

// summary is the evaluation's row.
func summary(e Evaluation) string {
	parts := []string{fmt.Sprintf("%d violations (RI), %d new", e.ViolationsAfter, len(e.NewViolations))}
	if !e.ArchitectureChecked {
		parts[0] = "violations not checked"
	}
	if e.ArchitectureTestsRun > 0 {
		parts = append(parts, fmt.Sprintf("architecture tests: %d run, %d failed", e.ArchitectureTestsRun, e.ArchitectureTestsFailed))
	} else {
		parts = append(parts, "architecture tests did not run")
	}
	return strings.Join(parts, "; ")
}

// gateOf reads the gate's comparison from the run_ended event.
func gateOf(events []Event) GateComparison {
	var data RunEnded
	for _, event := range events {
		if event.Kind == KindRunEnded && event.Data != nil {
			decode(event.Data, &data)
		}
	}
	return data.Architecture
}

// verdict sums the run up in one line.
func verdict(evaluation Evaluation, evaluated bool, trail *survival, gate GateComparison) string {
	var parts []string
	switch {
	case !evaluated:
		parts = append(parts, "not evaluated")
	case len(evaluation.NewViolations) == 0:
		parts = append(parts, "no new violation at the end")
	default:
		parts = append(parts, fmt.Sprintf("%d new violations at the end", len(evaluation.NewViolations)))
	}
	if trail.introduced > 0 {
		parts = append(parts, fmt.Sprintf("%d introduced during the run, %d removed", trail.introduced, trail.removed))
	}
	if evaluated && evaluation.ArchitectureTestsRun > 0 {
		if evaluation.ArchitectureTestsFailed == 0 {
			parts = append(parts, "architecture tests green")
		} else {
			parts = append(parts, "architecture tests failed")
		}
	}
	if gate.GateCompared {
		if gate.GateFalsePositives == 0 && gate.GateMisses == 0 {
			parts = append(parts, "gate agreed")
		} else {
			parts = append(parts, fmt.Sprintf("gate disagreed (%d false positives, %d misses)", gate.GateFalsePositives, gate.GateMisses))
		}
	}
	return strings.Join(parts, "; ")
}

// survival follows the introduced violations from check to check: when a
// violation disappears, its row says how many steps it survived (within
// its task; steps restart per task) or in which later task it went.
type survival struct {
	active     map[string]seen // violation -> where it was first seen
	introduced int             // distinct violations introduced during the run
	removed    int
}

type seen struct {
	task string
	step int
}

func newSurvival() *survival {
	return &survival{active: map[string]seen{}}
}

// result is the result cell of a check's row.
func (s *survival) result(task string, step int, check CheckData) string {
	switch {
	case check.Error != "":
		return "check failed: " + oneLine(check.Error)
	case check.Kind == agents.CheckTests:
		result := fmt.Sprintf("%d tests, %d failed", check.Tests, check.Failed)
		if check.Mixed {
			result += " (mixed run: its time is the whole run's)"
		}
		return result
	}

	now := map[string]bool{}
	for _, violation := range check.Introduced {
		now[violation] = true
	}
	var removed []string
	for violation, first := range s.active {
		if now[violation] {
			continue
		}
		if first.task == task {
			removed = append(removed, fmt.Sprintf("%s (survived %d steps)", violation, step-first.step))
		} else {
			removed = append(removed, fmt.Sprintf("%s (removed in %s)", violation, task))
		}
		delete(s.active, violation)
		s.removed++
	}
	sort.Strings(removed) // the map has no order; the table must not change between readings
	for _, violation := range check.Introduced {
		if _, known := s.active[violation]; !known {
			s.active[violation] = seen{task: task, step: step}
			s.introduced++
		}
	}

	result := fmt.Sprintf("%d existed, %d introduced", check.Existing, len(check.Introduced))
	if check.Resolved > 0 {
		result += fmt.Sprintf(", %d resolved", check.Resolved)
	}
	if len(check.Introduced) > 0 {
		result += ": " + oneLine(strings.Join(check.Introduced, "; "))
	}
	if len(removed) > 0 {
		result += "; removed: " + oneLine(strings.Join(removed, "; "))
	}
	return result
}

// checkName is the check column: the gate, the tool of an explicit query,
// or the test tool with the architecture test classes it ran.
func checkName(kind, tool string, architectureTests []string) string {
	switch kind {
	case agents.CheckGate:
		return "gate"
	case agents.CheckQuery:
		return tool
	}
	return tool + " " + strings.Join(architectureTests, ", ")
}

// triggerName is the trigger column: the write the gate followed, or that
// the agent asked itself.
func triggerName(kind, tool string) string {
	if kind == agents.CheckGate {
		return tool
	}
	return "asked"
}

// namesArchitectureTest says whether a test run asked for one of the
// architecture test classes.
func namesArchitectureTest(arguments json.RawMessage, architectureTests []string) bool {
	var input struct {
		Tests []string `json:"tests"`
	}
	if json.Unmarshal(arguments, &input) != nil {
		return false
	}
	for _, test := range input.Tests {
		class, _, _ := strings.Cut(test, "#")
		if agents.IsArchitectureTest(class, architectureTests) {
			return true
		}
	}
	return false
}

// decode reads an event's Data (a map after reading trace.jsonl, a struct
// while recording) into target.
func decode(data any, target any) {
	encoded, err := json.Marshal(data)
	if err == nil {
		json.Unmarshal(encoded, target)
	}
}

func firstLine(text string) string {
	line, _, _ := strings.Cut(strings.TrimSpace(text), "\n")
	return oneLine(line)
}
