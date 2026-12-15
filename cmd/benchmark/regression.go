package main

import (
	"context"
	"fmt"
	"os"
	"os/exec"
	"path/filepath"
	"strings"
	"time"

	"multi_agent/internal/benchmark"
	"multi_agent/internal/telemetry"
	"multi_agent/internal/version"
)

// regressionOptions are the settings of a regression run.
type regressionOptions struct {
	Sources map[string]string // task set name -> clone of its project
	Work    string            // the folder for the copies and the results
	Model   string
	Effort  string
	Modes   []string // e.g. baseline, ri_manager
	Series  string   // passed on to agentic-se when set
}

// regressionCell is one task of the suite with the text the team gets.
type regressionCell struct {
	TaskSet string
	Task    string
	Prompt  string // "task" or "task_ticket"
}

// regressionCells are the smoke test of a harness version: two tasks of
// spring-modular-monolith and one of notjusttours, small enough to run in
// about 20 minutes per condition with the hidden tests only.
var regressionCells = []regressionCell{
	{TaskSet: "spring-modular-monolith", Task: "C2", Prompt: "task"},
	{TaskSet: "spring-modular-monolith", Task: "D2", Prompt: "task"},
	{TaskSet: "notjusttours", Task: "M2", Prompt: "task_ticket"},
}

// regressionRow is the outcome of one cell in one mode.
type regressionRow struct {
	Cell    regressionCell
	Mode    string
	Tries   int
	Passed  bool
	Record  *telemetry.TaskRecord
	Problem string
}

// regression runs every cell in every mode: prepare a copy, run agentic-se
// with the hidden and the architecture tests as the evaluation, and read
// its record. A cell passes when the team is done, the hidden tests ran and
// passed, and no repair was needed. A failed cell runs once more (one run
// of a nondeterministic model fails by chance now and then); two failures
// make the suite red. The report is written after every cell.
//
// It answers "does the harness still work end to end in every mode", not
// "are the prompts good": tuning prompts against it would be tuning
// against the benchmark.
func regression(ctx context.Context, options regressionOptions, reportPath string) bool {
	started := time.Now()
	var rows []regressionRow
	allPassed := true
	for _, cell := range regressionCells {
		for _, mode := range options.Modes {
			row := regressionRow{Cell: cell, Mode: mode}
			for row.Tries < 2 && !row.Passed {
				row.Tries++
				record, problem := regressionRun(ctx, options, cell, mode, row.Tries)
				row.Record, row.Problem = record, problem
				row.Passed = problem == "" && regressionPassed(record)
				fmt.Printf("=== %s %s %s, try %d: passed %v %s\n", cell.Task, cell.Prompt, mode, row.Tries, row.Passed, problem)
			}
			allPassed = allPassed && row.Passed
			rows = append(rows, row)
			if err := os.WriteFile(reportPath, []byte(regressionReport(options, rows, started)), 0o644); err != nil {
				fmt.Fprintln(os.Stderr, "benchmark: the report could not be written:", err)
			}
		}
	}
	return allPassed
}

// regressionRun prepares a fresh copy for one try of a cell and runs the
// team on it with agentic-se, from this repository (go run), so that the
// checked-out program makes the run. It returns the run's record.
func regressionRun(ctx context.Context, options regressionOptions, cell regressionCell, mode string, try int) (*telemetry.TaskRecord, string) {
	folder := filepath.Join("benchmark", "tasks", cell.TaskSet)
	project, tasks, err := benchmark.Load(folder)
	if err != nil {
		return nil, err.Error()
	}
	task, err := benchmark.Find(tasks, cell.Task)
	if err != nil {
		return nil, err.Error()
	}
	text := task.Task
	if cell.Prompt == "task_ticket" {
		text = task.TaskTicket
	}
	if text == "" {
		return nil, fmt.Sprintf("%s has no %s text", cell.Task, cell.Prompt)
	}
	dest := filepath.Join(options.Work, fmt.Sprintf("%s-%s-%s-%d", cell.Task, cell.Prompt, mode, try))
	if err := benchmark.Prepare(ctx, project, task, options.Sources[cell.TaskSet], dest); err != nil {
		return nil, "prepare: " + err.Error()
	}

	results := filepath.Join(options.Work, "results")
	// "ri_manager+gate" is the gate condition: ri_manager with -gate.
	agentMode, gate := strings.CutSuffix(mode, "+gate")
	args := []string{"run", "./cmd/agentic-se", "-mode", agentMode, "-model", options.Model, "-project", dest, "-task", text,
		"-hidden", filepath.Join(task.Folder, task.HiddenTests), "-task-set", folder, "-full-suite=false", "-runs", results}
	if gate {
		args = append(args, "-gate")
	}
	if options.Effort != "" {
		args = append(args, "-effort", options.Effort)
	}
	if options.Series != "" {
		args = append(args, "-series", options.Series)
	}
	before := recordCount(results)
	command := exec.CommandContext(ctx, "go", args...)
	command.Stdout, command.Stderr = os.Stdout, os.Stderr
	if err := command.Run(); err != nil {
		return nil, "agentic-se: " + err.Error()
	}
	records, err := telemetry.ReadJSONLines(filepath.Join(results, "telemetry.jsonl"))
	if err != nil || len(records) <= before {
		return nil, "the run wrote no telemetry record"
	}
	return &records[len(records)-1], ""
}

// recordCount is how many records the results folder holds already.
func recordCount(results string) int {
	records, err := telemetry.ReadJSONLines(filepath.Join(results, "telemetry.jsonl"))
	if err != nil {
		return 0
	}
	return len(records)
}

// regressionPassed: the team is done, the hidden tests ran and passed, and
// one plan was enough.
func regressionPassed(record *telemetry.TaskRecord) bool {
	return record != nil && record.Status == "done" && record.Quality != nil &&
		record.Quality.HiddenTestsRun > 0 && record.Quality.HiddenTestsFailed == 0 && record.RepairRounds == 0
}

// regressionReport writes the suite's result as Markdown.
func regressionReport(options regressionOptions, rows []regressionRow, started time.Time) string {
	var text strings.Builder
	fmt.Fprintf(&text, "# Regression suite, harness %s\n\n", version.Harness)
	fmt.Fprintf(&text, "- Date: %s\n- Model: %s\n- Effort: %s\n- Modes: %s\n", started.Format("2006-01-02 15:04"),
		options.Model, options.Effort, strings.Join(options.Modes, ", "))
	if len(rows) > 0 && rows[0].Record != nil {
		fmt.Fprintf(&text, "- Prompt hash: `%s`\n- Config hash: `%s`\n- Program commit: `%s` (dirty: %v)\n", rows[0].Record.Setup.PromptHash,
			rows[0].Record.Setup.ConfigHash, rows[0].Record.Setup.ToolCommit, rows[0].Record.Setup.ToolDirty)
	}
	text.WriteString("\nA cell passes when the team is done, the hidden tests ran and passed, and no repair was needed; " +
		"a failed cell runs once more. The evaluation runs the hidden and the architecture tests, not the whole suite.\n\n")
	text.WriteString("| Task | Prompt | Mode | Result | Tries | Status | Tokens | Model calls | Read calls | Exploration reads | Plan refusals | Task set hash |\n")
	text.WriteString("|---|---|---|---|---:|---|---:|---:|---:|---:|---:|---|\n")
	passed := 0
	for _, row := range rows {
		result := "failed"
		if row.Passed {
			result = "passed"
			passed++
		}
		if row.Record == nil {
			fmt.Fprintf(&text, "| %s | %s | %s | %s | %d | %s | – | – | – | – | – | – |\n",
				row.Cell.Task, row.Cell.Prompt, row.Mode, result, row.Tries, row.Problem)
			continue
		}
		record := row.Record
		hash := record.Setup.TaskSetHash
		if len(hash) > 12 {
			hash = hash[:12]
		}
		fmt.Fprintf(&text, "| %s | %s | %s | %s | %d | %s | %d | %d | %d | %d | %d | `%s` |\n",
			row.Cell.Task, row.Cell.Prompt, row.Mode, result, row.Tries, record.Status, record.Tokens.Total, record.Steps,
			record.Exploration.ReadCalls, record.Exploration.ExplorationReads, record.PlanRefusals, hash)
	}
	fmt.Fprintf(&text, "\n%d of %d cells passed.\n", passed, len(rows))
	return text.String()
}
