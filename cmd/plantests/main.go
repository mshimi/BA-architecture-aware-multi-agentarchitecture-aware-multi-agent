// plantests lists the test classes the manager's plans named in a series,
// where each name appeared first in the manager's conversation (the worker
// roles, the facts the Repository Intelligence prepared, a tool result, or
// nowhere), and whether the test starts the application context. It reads
// what agentic-se saved and calls no model.
//
//	plantests -project D:\...\demo -commit 50f93f7 results-v2.5-N2 results-v2.5-N3
//	plantests ... -reevaluated reevaluate-v2.5.1.txt -out plantests.md
//
// -project and -commit name the project under test at its pinned commit;
// its test classes are read with git. -reevaluated is a file of lines
// "<project folder name> | ... | failed: none" that overrides the
// telemetry's verdict of the runs it names (passed when "failed: none").
package main

import (
	"bufio"
	"flag"
	"fmt"
	"os"
	"path/filepath"
	"regexp"
	"sort"
	"strconv"
	"strings"

	"multi_agent/internal/telemetry"
)

// A row is one planning of one task, with the tests its plan named.
type row struct {
	Series, Condition string
	Repetition        int
	TaskID, Planning  string
	Passed            bool
	Tests             []testRow
	Reasons           []string
	Problem           string // why the planning has no plan
}

type testRow struct {
	plannedTest
	Kind   string
	Source source
}

func main() {
	project := flag.String("project", "", "the project under test (a git clone)")
	commit := flag.String("commit", "", "the pinned commit of the project")
	reevaluated := flag.String("reevaluated", "", "verdicts that override the telemetry (optional)")
	out := flag.String("out", "", "write the Markdown into this file instead of printing it")
	flag.Parse()
	if *project == "" || *commit == "" || flag.NArg() == 0 {
		fmt.Fprintln(os.Stderr, "usage: plantests -project <clone> -commit <commit> [-reevaluated file] [-out file] <results folder>...")
		os.Exit(2)
	}
	if err := run(*project, *commit, *reevaluated, *out, flag.Args()); err != nil {
		fmt.Fprintln(os.Stderr, "plantests:", err)
		os.Exit(1)
	}
}

func run(project, commit, reevaluatedPath, out string, folders []string) error {
	classes, err := newClassifier(project, commit)
	if err != nil {
		return fmt.Errorf("reading the tests of %s at %s: %w", project, commit, err)
	}
	overrides := map[string]bool{}
	if reevaluatedPath != "" {
		if overrides, err = readOverrides(reevaluatedPath); err != nil {
			return err
		}
	}
	var rows []row
	for _, folder := range folders {
		records, err := telemetry.ReadJSONLines(filepath.Join(folder, "telemetry.jsonl"))
		if err != nil {
			return err
		}
		for _, record := range records {
			found, err := taskRows(folder, record, overrides, classes)
			if err != nil {
				return fmt.Errorf("task %s: %w", record.TaskID, err)
			}
			rows = append(rows, found...)
		}
	}
	sort.SliceStable(rows, func(i, j int) bool {
		a, b := rows[i], rows[j]
		if a.Series != b.Series {
			return a.Series < b.Series
		}
		if a.Condition != b.Condition {
			return conditionOrder(a.Condition) < conditionOrder(b.Condition)
		}
		return a.Repetition < b.Repetition
	})
	text := markdown(rows)
	if out == "" {
		fmt.Print(text)
		return nil
	}
	return os.WriteFile(out, []byte(text), 0o644)
}

func taskRows(folder string, record telemetry.TaskRecord, overrides map[string]bool, classes *classifier) ([]row, error) {
	name := filepath.Base(strings.ReplaceAll(record.Project, `\`, "/"))
	passed := record.Success
	if v, ok := overrides[name]; ok {
		passed = v
	}
	repetition, _ := strconv.Atoi(name[strings.LastIndex(name, "-")+1:])
	plannings, err := readPlannings(filepath.Join(folder, "task-"+record.TaskID))
	if err != nil {
		return nil, err
	}
	var rows []row
	earlier := map[string]bool{}
	for _, p := range plannings {
		r := row{Series: record.Setup.Series, Condition: record.Condition, Repetition: repetition,
			TaskID: record.TaskID, Planning: p.Name, Passed: passed}
		call, index, ok := acceptedFinish(p.Messages)
		if !ok {
			r.Problem = "no accepted finish"
			rows = append(rows, r)
			continue
		}
		plan := readPlan(call.Arguments)
		segs := segments(p.Messages, index)
		for _, t := range plan.Tests {
			r.Tests = append(r.Tests, testRow{plannedTest: t, Kind: classes.kind(t.Simple), Source: firstSource(t.Simple, segs, earlier)})
		}
		for _, t := range plan.Tests {
			earlier[t.Simple] = true
		}
		r.Reasons = plan.Reasons
		rows = append(rows, r)
	}
	return rows, nil
}

func conditionOrder(c string) int {
	switch c {
	case "baseline":
		return 0
	case "ri_manager":
		return 1
	case "ri_manager+gate":
		return 2
	}
	return 3
}

var overrideLine = regexp.MustCompile(`^(\S+)\s*\|.*\|\s*failed:\s*(.*)$`)

func readOverrides(path string) (map[string]bool, error) {
	file, err := os.Open(path)
	if err != nil {
		return nil, err
	}
	defer file.Close()
	verdicts := map[string]bool{}
	scanner := bufio.NewScanner(file)
	scanner.Buffer(make([]byte, 1<<20), 1<<20)
	for scanner.Scan() {
		if m := overrideLine.FindStringSubmatch(scanner.Text()); m != nil {
			verdicts[m[1]] = strings.TrimSpace(m[2]) == "none"
		}
	}
	return verdicts, scanner.Err()
}
