package telemetry

import (
	"fmt"
	"sort"
	"strings"
)

// CheckSeries makes sure records were made by the same program with the
// same settings before their numbers are put together. All records share
// the harness version, the three hashes, the model and the architecture
// test classes of the evaluation. The conditions of a series differ by
// design (the mode, the gate, the efforts per role), so those are compared
// within a condition: records with the same Condition must have the same
// efforts and the same gate. The error names the first two records that
// differ and the field. Old records without hashes are equal to each
// other, so a v1 series passes.
func CheckSeries(records []TaskRecord) error {
	if len(records) == 0 {
		return nil
	}
	first := records[0]
	for i, record := range records[1:] {
		if problem := differ(first, record, seriesFields); problem != "" {
			return fmt.Errorf("records 1 (%s) and %d (%s) differ in %s", first.TaskID, i+2, record.TaskID, problem)
		}
	}
	firstOf := map[string]int{} // condition -> index of its first record
	for i, record := range records {
		condition := conditionOf(record)
		j, seen := firstOf[condition]
		if !seen {
			firstOf[condition] = i
			continue
		}
		if problem := differ(records[j], record, conditionFields); problem != "" {
			return fmt.Errorf("records %d (%s) and %d (%s) of condition %s differ in %s",
				j+1, records[j].TaskID, i+1, record.TaskID, condition, problem)
		}
	}
	return nil
}

// field is one value two records of a series must share.
type field struct {
	name  string
	value func(TaskRecord) string
}

// seriesFields are what every record of a series shares.
var seriesFields = []field{
	{"Harness", func(r TaskRecord) string { return r.Setup.Harness }},
	{"PromptHash", func(r TaskRecord) string { return r.Setup.PromptHash }},
	{"ConfigHash", func(r TaskRecord) string { return r.Setup.ConfigHash }},
	{"TaskSetHash", func(r TaskRecord) string { return r.Setup.TaskSetHash }},
	{"Model", func(r TaskRecord) string { return r.Model }},
	{"ArchitectureTests", func(r TaskRecord) string { return strings.Join(r.Setup.ArchitectureTests, ",") }},
}

// conditionFields are what the records of one condition share besides.
var conditionFields = []field{
	{"Effort", func(r TaskRecord) string { return r.Setup.Effort }},
	{"Efforts", func(r TaskRecord) string { return effortsText(r.Setup.Efforts) }},
	{"Gate", func(r TaskRecord) string { return fmt.Sprint(r.Setup.Gate) }},
}

// differ names the first field two records differ in, with both values,
// or "".
func differ(a, b TaskRecord, fields []field) string {
	for _, field := range fields {
		x, y := field.value(a), field.value(b)
		if x != y {
			return fmt.Sprintf("%s: %s vs %s", field.name, short(x), short(y))
		}
	}
	return ""
}

// effortsText writes the efforts per role in a fixed order, e.g.
// "coder=low,manager=high,tester=low".
func effortsText(efforts map[string]string) string {
	var parts []string
	for role, effort := range efforts {
		parts = append(parts, role+"="+effort)
	}
	sort.Strings(parts)
	return strings.Join(parts, ",")
}

// short shows a hash by its first 12 characters.
func short(value string) string {
	if value == "" {
		return "(none)"
	}
	if len(value) == 64 {
		return value[:12] + "…"
	}
	return value
}
