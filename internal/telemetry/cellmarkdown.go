package telemetry

import (
	"fmt"
	"sort"
	"strings"
)

// CellMarkdown writes the cells as one table per problem (the first two
// letters of the task id, e.g. Z1 for Z1A, Z1B, Z1C): the conditions as
// columns, and per task the solved count, one row per label, the medians,
// the R1 directions, the R2 figures and the runs that wait for a look by
// hand. Label counts may add up to more than the not-solved count, because
// a run can carry two labels; the solved row always adds up.
func CellMarkdown(cells []Cell) string {
	var text strings.Builder
	for _, problem := range problemsOf(cells) {
		conditions := conditionsOf(cells, problem)
		fmt.Fprintf(&text, "## %s\n\n| Task | %s |\n|---|%s\n", problem, strings.Join(conditions, " | "), strings.Repeat("---|", len(conditions)))
		for _, task := range tasksOf(cells, problem) {
			row := func(name string, value func(Cell) string) {
				fmt.Fprintf(&text, "| %s %s |", task, name)
				for _, condition := range conditions {
					cell := cellOf(cells, task, condition)
					if cell.Runs == 0 {
						text.WriteString(" – |") // no run of this task under this condition
						continue
					}
					fmt.Fprintf(&text, " %s |", value(cell))
				}
				text.WriteString("\n")
			}
			row("solved", func(c Cell) string { return fmt.Sprintf("%d/%d", c.Solved, c.Runs) })
			for _, label := range labelsOf(cells, task) {
				row(label, func(c Cell) string { return count(c.Labels[label]) })
			}
			row("median weighted tokens", func(c Cell) string { return fmt.Sprintf("%.0fk", c.MedianWeighted/1000) })
			row("median seconds", func(c Cell) string { return fmt.Sprintf("%.0f", c.MedianSeconds) })
			row("R1 direction", func(c Cell) string { return counts(c.Direction) })
			row("R2 figures observed", func(c Cell) string { return count(c.Figures) })
			row("adjudicated", func(c Cell) string { return strings.Join(c.Adjudicated, ", ") })
		}
		text.WriteString("\n")
	}
	return text.String()
}

func problemsOf(cells []Cell) []string {
	return distinct(cells, func(c Cell) string { return problemOf(c.Task) })
}

func tasksOf(cells []Cell, problem string) []string {
	var tasks []string
	for _, cell := range cells {
		if problemOf(cell.Task) == problem {
			tasks = appendDistinct(tasks, cell.Task)
		}
	}
	return tasks
}

func conditionsOf(cells []Cell, problem string) []string {
	var conditions []string
	for _, cell := range cells {
		if problemOf(cell.Task) == problem {
			conditions = appendDistinct(conditions, cell.Condition)
		}
	}
	sort.Slice(conditions, func(a, b int) bool { return conditionRank(conditions[a]) < conditionRank(conditions[b]) })
	return conditions
}

func labelsOf(cells []Cell, task string) []string {
	var labels []string
	for _, cell := range cells {
		if cell.Task != task {
			continue
		}
		for label := range cell.Labels {
			labels = appendDistinct(labels, label)
		}
	}
	sort.Strings(labels)
	return labels
}

func cellOf(cells []Cell, task, condition string) Cell {
	for _, cell := range cells {
		if cell.Task == task && cell.Condition == condition {
			return cell
		}
	}
	return Cell{}
}

// problemOf is the problem a task text belongs to: Z1 for Z1A.
func problemOf(task string) string {
	if len(task) > 2 {
		return task[:2]
	}
	return task
}

func distinct(cells []Cell, key func(Cell) string) []string {
	var values []string
	for _, cell := range cells {
		values = appendDistinct(values, key(cell))
	}
	return values
}

func appendDistinct(values []string, value string) []string {
	for _, existing := range values {
		if existing == value {
			return values
		}
	}
	return append(values, value)
}

func count(n int) string {
	if n == 0 {
		return ""
	}
	return fmt.Sprint(n)
}

func counts(values map[string]int) string {
	var keys []string
	for key := range values {
		keys = append(keys, key)
	}
	sort.Strings(keys)
	var parts []string
	for _, key := range keys {
		parts = append(parts, fmt.Sprintf("%s %d", key, values[key]))
	}
	return strings.Join(parts, ", ")
}
