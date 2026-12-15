package agents

import (
	"context"
	"fmt"
	"strings"
	"time"

	"multi_agent/internal/llm"
	"multi_agent/internal/tools"
)

// gateNote is added to the architecture query's description in the gate
// condition, so that the coder does not double every write with a call of
// its own.
const gateNote = " The harness already checks the module rules after every apply_patch, move_file and delete_file " +
	"and adds the result to the tool's answer; ask yourself after other changes."

// architectureCheck checks the module rules after a tool call when one is
// due: after an explicit architecture query of any role (the manager
// planning a repair, the tester giving its verdict, the coder), and in the
// gate condition after every successful write. The loop decides by the
// tool's capability, not its name: the architecture capability is the
// query (ri_violations), the write capability the tools that change files
// (apply_patch, move_file, delete_file); run_command is execute, so it is
// not one of them. It returns the check and the line for the tool's
// answer; ok is false when no check was due. A failed check never fails
// the write: the line says so, and the write stands.
func (r *Runtime) architectureCheck(ctx context.Context, task Task, step int, tool string, capability tools.Capability, result tools.Result) (check ArchitectureCheck, line string, ok bool) {
	if r.Gate == nil || result.IsError {
		return ArchitectureCheck{}, "", false
	}
	explicit := capability == tools.CapabilityArchitecture
	afterWrite := r.GateAfterWrites && capability == tools.CapabilityWrite
	if !explicit && !afterWrite {
		return ArchitectureCheck{}, "", false
	}

	started := time.Now()
	now, err := r.Gate.Check(ctx)
	check = ArchitectureCheck{Kind: CheckGate, Step: step, Trigger: tool, Duration: time.Since(started)}
	if explicit {
		check.Kind = CheckQuery
	}
	if err != nil {
		check.Error = err.Error()
		if explicit {
			return check, fmt.Sprintf("module rules: check failed (%s)", err), true
		}
		return check, fmt.Sprintf("module rules: check failed (%s); run build_validate", err), true
	}
	check.Violations = now.Violations
	check.Groups = now.Groups
	check.Introduced = introducedUnits(now)
	check.Existing = now.Edges.Remaining + now.Rules.Remaining
	check.Resolved = now.Edges.Resolved + now.Rules.Resolved
	if explicit {
		return check, queryLine(now), true
	}
	return check, gateLine(now), true
}

// introducedUnits lists what the check found new, the cyclic edges first,
// each named for what it is.
func introducedUnits(result tools.GateResult) []string {
	var units []string
	for _, edge := range result.Edges.Introduced {
		units = append(units, "cyclic edge "+edge)
	}
	return append(units, result.Rules.Introduced...)
}

// gateLine is the gate's answer after a write: the numbers of cyclic edges
// and other rules against the run's start, what the change introduced, the
// cycle groups as they stand now, and, when something was introduced, the
// order to fix it. A write that leaves a cycle untouched and a write that
// resolves it get different numbers, so progress and standstill are told
// apart.
func gateLine(result tools.GateResult) string {
	introduced := introducedUnits(result)
	var text strings.Builder
	text.WriteString(numbersLine("module rules", result) + "\n")
	if len(introduced) > 0 {
		text.WriteString("introduced by your change:\n")
		for _, unit := range introduced {
			text.WriteString("- " + unit + "\n")
		}
	}
	text.WriteString(groupsLines(result.Groups))
	if len(introduced) > 0 {
		pronoun := "it"
		if len(introduced) > 1 {
			pronoun = "them"
		}
		text.WriteString("\nfix " + pronoun + " before you go on.")
	}
	return text.String()
}

// queryLine answers an explicit architecture query of any role, in words
// that fit every role: the same numbers against the run's start, what was
// introduced since, and the cycle groups now. It is what a repair plan or a
// tester's verdict rests on: fix what the team broke, not the whole module.
func queryLine(result tools.GateResult) string {
	introduced := introducedUnits(result)
	var text strings.Builder
	text.WriteString(numbersLine("module rules since the run started", result) + "\n")
	if len(introduced) > 0 {
		text.WriteString("introduced since the run started:\n")
		for _, unit := range introduced {
			text.WriteString("- " + unit + "\n")
		}
	}
	text.WriteString(groupsLines(result.Groups))
	return text.String()
}

// numbersLine is the first line of both answers.
func numbersLine(label string, result tools.GateResult) string {
	return fmt.Sprintf("%s: cyclic edges: %s; other rules: %s", label, numbers(result.Edges), numbers(result.Rules))
}

func numbers(d tools.GateDiff) string {
	return fmt.Sprintf("%d remaining, %d resolved, %d introduced", d.Remaining, d.Resolved, len(d.Introduced))
}

// groupsLines names the cycle groups as they stand now, or that there is
// none, so that a shrinking group is visible as progress.
func groupsLines(groups []string) string {
	if len(groups) == 0 {
		return "cycle groups now: none"
	}
	var text strings.Builder
	text.WriteString("cycle groups now:")
	for _, group := range groups {
		text.WriteString("\n- " + group)
	}
	return text.String()
}

// withGateNote adds gateNote to the description of the architecture
// query, in the gate condition and for a role that writes.
func (r *Runtime) withGateNote(role Role, definitions []llm.Tool) []llm.Tool {
	if !r.GateAfterWrites || !role.has(tools.CapabilityWrite) {
		return definitions
	}
	for i, definition := range definitions {
		if capability, _ := r.tools.Capability(definition.Name); capability == tools.CapabilityArchitecture {
			definitions[i].Description += gateNote
		}
	}
	return definitions
}

// testsCheck is the check a test run makes when it ran one of the
// project's architecture test classes (by full or simple name): the team
// saw the module rules' verdict. A test run is a result with test classes;
// tool is the tool that ran them. ok is false for other calls. A run that
// had other classes too is Mixed: its time is the whole run's.
func testsCheck(task Task, step int, tool string, result tools.Result) (check ArchitectureCheck, ok bool) {
	check = ArchitectureCheck{Kind: CheckTests, Step: step, Trigger: tool, Duration: time.Duration(result.Seconds * float64(time.Second))}
	for _, class := range result.Classes {
		if IsArchitectureTest(class.Class, task.ArchitectureTests) {
			ok = true
			check.Tests += class.Tests
			check.Failed += class.Failed
		} else {
			check.Mixed = true
		}
	}
	return check, ok
}

// IsArchitectureTest says whether a test class is one of the project's
// architecture tests, by its full or its simple name.
func IsArchitectureTest(class string, architectureTests []string) bool {
	simple := class[strings.LastIndex(class, ".")+1:]
	for _, test := range architectureTests {
		if class == test || simple == test {
			return true
		}
	}
	return false
}
