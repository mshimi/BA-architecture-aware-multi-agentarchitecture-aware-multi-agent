package main

import (
	"fmt"
	"sort"
	"strings"
)

// The source columns in this order; tool names not listed here follow.
var sourceColumns = []string{
	sourceRoleText, sourceRIContext, sourceRepairReport, sourceUserText,
	"ri_tests", "ri_trace", "ri_modules", "ri_violations",
	"search_code", "list_files", "read_file", "git_diff", "git_status",
	sourceEarlierPlan, sourceNone,
}

func markdown(rows []row) string {
	var b strings.Builder
	columns := presentSources(rows)

	b.WriteString("# Tests in the plans\n\n")
	b.WriteString("Kinds: **app** starts the application context or a module of it with JPA (`@SpringBootTest`, " +
		"`@ApplicationModuleTest`); slice starts a Spring slice without the repositories; plain starts no Spring. " +
		"A test's source is the first part of the manager's conversation before its plan that names the class.\n\n")

	b.WriteString("## Summary per series and condition\n\n")
	b.WriteString("| Series | Condition | Plannings | Tests | app tests | Plans with an app test | Source of the plans' first app test |")
	for _, c := range columns {
		b.WriteString(" " + c + " |")
	}
	b.WriteString("\n|---|---|---:|---:|---:|---:|---|" + strings.Repeat("---:|", len(columns)) + "\n")
	for _, g := range groups(rows) {
		var tests, app, withApp int
		bySource := map[string]int{}
		firstApp := map[string]int{}
		for _, r := range g {
			tests += len(r.Tests)
			found := false
			for _, t := range r.Tests {
				bySource[t.Source.Kind]++
				if t.Kind == kindApp {
					app++
					if !found {
						found = true
						withApp++
						firstApp[t.Source.Kind]++
					}
				}
			}
		}
		fmt.Fprintf(&b, "| %s | %s | %d | %d | %d | %d | %s |", g[0].Series, g[0].Condition, len(g), tests, app, withApp, counts(firstApp))
		for _, c := range columns {
			fmt.Fprintf(&b, " %d |", bySource[c])
		}
		b.WriteString("\n")
	}

	b.WriteString("\n## Plannings\n\n")
	b.WriteString("| Series | Condition | Run | Planning | Verdict | Tests | app | slice | Sources |\n|---|---|---:|---|---|---:|---:|---:|---|\n")
	for _, r := range rows {
		var app, slice int
		bySource := map[string]int{}
		for _, t := range r.Tests {
			bySource[t.Source.Kind]++
			switch t.Kind {
			case kindApp:
				app++
			case kindSlice:
				slice++
			}
		}
		sources := counts(bySource)
		if r.Problem != "" {
			sources = r.Problem
		}
		fmt.Fprintf(&b, "| %s | %s | %d | %s | %s | %d | %d | %d | %s |\n",
			r.Series, r.Condition, r.Repetition, r.Planning, verdict(r.Passed), len(r.Tests), app, slice, sources)
	}

	b.WriteString("\n## The tests of each plan\n\n")
	for _, r := range rows {
		fmt.Fprintf(&b, "### %s %s %d, %s (%s, task %s)\n\n", r.Series, r.Condition, r.Repetition, r.Planning, verdict(r.Passed), r.TaskID)
		if len(r.Tests) == 0 {
			b.WriteString("No tests.\n\n")
		} else {
			b.WriteString("| Test | Kind | In the plan | Source | Call |\n|---|---|---|---|---|\n")
			for _, t := range r.Tests {
				fmt.Fprintf(&b, "| %s | %s | %s | %s | %s |\n", t.Simple, t.Kind, strings.Join(t.Places, ", "), t.Source.Kind, cell(t.Source.Call))
			}
			b.WriteString("\n")
		}
		if len(r.Reasons) > 0 {
			b.WriteString("What the plan says about tests:\n\n")
			for _, reason := range r.Reasons {
				b.WriteString("- " + clip(reason, 300) + "\n")
			}
			b.WriteString("\n")
		}
	}
	return b.String()
}

// groups splits sorted rows into runs of one series and condition.
func groups(rows []row) [][]row {
	var out [][]row
	for i, r := range rows {
		if i == 0 || r.Series != rows[i-1].Series || r.Condition != rows[i-1].Condition {
			out = append(out, nil)
		}
		out[len(out)-1] = append(out[len(out)-1], r)
	}
	return out
}

func presentSources(rows []row) []string {
	present := map[string]bool{}
	for _, r := range rows {
		for _, t := range r.Tests {
			present[t.Source.Kind] = true
		}
	}
	var out []string
	for _, c := range sourceColumns {
		if present[c] {
			out = append(out, c)
			delete(present, c)
		}
	}
	var rest []string
	for c := range present {
		rest = append(rest, c)
	}
	sort.Strings(rest)
	return append(out, rest...)
}

func counts(m map[string]int) string {
	if len(m) == 0 {
		return "–"
	}
	keys := make([]string, 0, len(m))
	for k := range m {
		keys = append(keys, k)
	}
	sort.Slice(keys, func(i, j int) bool {
		if m[keys[i]] != m[keys[j]] {
			return m[keys[i]] > m[keys[j]]
		}
		return keys[i] < keys[j]
	})
	parts := make([]string, len(keys))
	for i, k := range keys {
		parts[i] = fmt.Sprintf("%s %d", k, m[k])
	}
	return strings.Join(parts, ", ")
}

func verdict(passed bool) string {
	if passed {
		return "passed"
	}
	return "failed"
}

func cell(s string) string {
	if s == "" {
		return ""
	}
	return "`" + strings.ReplaceAll(s, "|", `\|`) + "`"
}

func clip(s string, n int) string {
	s = strings.Join(strings.Fields(s), " ")
	if len(s) > n {
		return s[:n-3] + "..."
	}
	return s
}
