package main

import (
	"context"
	"encoding/json"
	"fmt"
	"os"
	"path/filepath"
	"strings"
	"time"

	"multi_agent/internal/agents"
	"multi_agent/internal/evaluation"
	"multi_agent/internal/manager"
	"multi_agent/internal/telemetry"
	"multi_agent/internal/trace"
)

// showReport prints how the task ended: the status and the tokens, the
// problem, the manager's questions and what it left open.
func showReport(report manager.Report) {
	fmt.Printf("== %s (%s): %d input tokens (%d cached), %d output tokens\n",
		report.Status, report.Mode, report.Usage.InputTokens, report.Usage.CachedTokens, report.Usage.OutputTokens)
	if report.Problem != "" {
		fmt.Println(report.Problem)
	}
	for _, round := range report.Questions {
		for _, question := range round.Questions {
			fmt.Printf("? (round %d) %s\n", round.Round, question)
		}
		if round.Round == 1 && report.Arbitrated {
			fmt.Printf("== arbiter: answered %d question(s), the manager plans again\n", len(round.Questions))
		}
	}
	for _, question := range report.OpenQuestions {
		fmt.Println("? (open)", question)
	}
}

// showEvaluation prints the evaluation in one line, and what could not be
// checked.
func showEvaluation(checked evaluation.Quality) {
	fmt.Printf("   build ok: %v; tests: %d run, %d failed; hidden tests: %d run, %d failed; architecture tests: %d run, %d failed; "+
		"new violations (RI, not judged): %d; changed files: %d (%d edits and %d new files not in a plan)\n",
		checked.BuildOK, checked.TestsRun, checked.TestsFailed+checked.TestErrors, checked.HiddenTestsRun, checked.HiddenTestsFailed,
		checked.ArchitectureTestsRun, checked.ArchitectureTestsFailed, len(checked.NewViolations),
		len(checked.ChangedFiles), len(checked.UnplannedEdits), len(checked.UnplannedNew))
	if checked.Problem != "" {
		fmt.Println("   could not check:", checked.Problem)
	}
	if checked.Properties != nil {
		solved := "undecided (adjudication)"
		if checked.Solved != nil {
			solved = fmt.Sprint(*checked.Solved)
		}
		fmt.Printf("   solved: %s; properties: %s; labels: %s\n", solved, propertiesLine(checked.Properties), strings.Join(checked.Labels, ", "))
		if checked.Undecidable != "" {
			fmt.Println("   not decidable:", checked.Undecidable)
		}
		if checked.SuiteSkipped != "" {
			fmt.Println("   suite skipped:", checked.SuiteSkipped)
		}
	}
}

// propertiesLine writes the properties in order, the inapplicable ones left out.
func propertiesLine(properties map[string]string) string {
	var parts []string
	for _, property := range []string{"P1", "P2", "P3", "P4", "P5", "P6"} {
		if verdict := properties[property]; verdict != "" && verdict != "n/a" {
			parts = append(parts, property+" "+verdict)
		}
	}
	return strings.Join(parts, ", ")
}

// modelFailure returns the error of the first model call that failed in a
// run (an agent task ends with an error only when its model call failed),
// or "" when every model call worked.
func modelFailure(report manager.Report) string {
	for _, outcome := range report.Planning {
		if outcome.Error != "" {
			return outcome.TaskID + ": " + outcome.Error
		}
	}
	if report.Arbitration != nil && report.Arbitration.Error != "" {
		return report.Arbitration.TaskID + ": " + report.Arbitration.Error
	}
	for _, run := range report.Runs {
		for _, task := range run.Tasks {
			if task.Outcome != nil && task.Outcome.Error != "" {
				return task.ID + ": " + task.Outcome.Error
			}
		}
	}
	return ""
}

// saveReport writes the report, its telemetry record and the manager's
// conversations next to the runs.
func saveReport(folder string, report manager.Report, record telemetry.TaskRecord) (string, error) {
	folder = filepath.Join(folder, "task-"+report.Task.ID)
	if err := os.MkdirAll(folder, 0o755); err != nil {
		return "", err
	}
	plannings := report.Planning
	if report.Arbitration != nil {
		plannings = append(append([]agents.Outcome(nil), plannings...), *report.Arbitration)
	}
	for _, planning := range plannings {
		content, _ := json.MarshalIndent(planning.Messages, "", "  ")
		if err := os.WriteFile(filepath.Join(folder, planning.TaskID+".messages.json"), content, 0o644); err != nil {
			return "", err
		}
	}
	content, err := json.MarshalIndent(record, "", "  ")
	if err != nil {
		return "", err
	}
	if err := os.WriteFile(filepath.Join(folder, "telemetry.json"), content, 0o644); err != nil {
		return "", err
	}
	content, err = json.MarshalIndent(report, "", "  ")
	if err != nil {
		return "", err
	}
	path := filepath.Join(folder, "report.json")
	return path, os.WriteFile(path, content, 0o644)
}

// saveDiff writes what the team changed in the project as diff.patch and
// records it in the trace.
func saveDiff(ctx context.Context, recorder *trace.Recorder, projectPath string) {
	patch, err := trace.Diff(ctx, projectPath)
	if err != nil {
		recorder.Record(trace.Event{Kind: trace.KindDiff, Reason: "the changes could not be read: " + err.Error()})
		return
	}
	if err := os.WriteFile(filepath.Join(recorder.Folder(), "diff.patch"), []byte(patch), 0o644); err != nil {
		recorder.Record(trace.Event{Kind: trace.KindDiff, Reason: "diff.patch could not be written: " + err.Error()})
		return
	}
	files := strings.Count(patch, "diff --git ")
	recorder.Record(trace.Event{Kind: trace.KindDiff, Text: fmt.Sprintf("%d files changed", files), Files: []string{"diff.patch"}})
}

// finishTrace writes trace.md and architecture.md from the trace and says
// where the trace is.
func finishTrace(recorder *trace.Recorder) {
	events, err := trace.Read(recorder.Folder())
	if err == nil {
		err = os.WriteFile(filepath.Join(recorder.Folder(), "trace.md"), []byte(trace.Markdown(events)), 0o644)
	}
	if err == nil {
		err = os.WriteFile(filepath.Join(recorder.Folder(), trace.ArchitectureFileName), []byte(trace.ArchitectureMarkdown(events)), 0o644)
	}
	if err == nil {
		err = recorder.Err()
	}
	if err != nil {
		fmt.Fprintln(os.Stderr, "agentic-se: the trace is not complete:", err)
		return
	}
	fmt.Println("trace:", filepath.Join(recorder.Folder(), "trace.md"))
}

// The trace keeps typed copies of what the run records (trace.RunStarted,
// trace.Evaluation, trace.RunEnded): the trace declares what it reads, and
// this package fills it from the config, the evaluation and the telemetry.

// runStartedEvent is the first event of a trace: the run's settings and
// the snapshot of the module rules it starts from (nil when not known).
func runStartedEvent(cfg config, setup telemetry.Setup, started time.Time, violationsBefore []string) trace.Event {
	return trace.Event{Kind: trace.KindRunStarted, Time: started, Data: trace.RunStarted{
		Task: cfg.Task, Mode: string(cfg.Mode), Provider: cfg.LLM.Provider, Model: cfg.LLM.Model,
		Project: cfg.ProjectPath, ProjectCommit: projectCommit(cfg.ProjectPath),
		HiddenTests: cfg.HiddenTests, Raw: cfg.TraceRaw,
		ToolCommit: setup.ToolCommit, ToolDirty: setup.ToolDirty, Limits: traceLimits(setup.Limits),
		MaxRunTokens: setup.MaxRunTokens, TokenCounting: setup.TokenCounting,
		Effort: setup.Effort, MaxAnswer: setup.MaxAnswer,
		Harness: setup.Harness, PromptHash: setup.PromptHash, ConfigHash: setup.ConfigHash,
		TaskSetHash: setup.TaskSetHash, BenchmarkTask: setup.Task, PinnedCommit: setup.ProjectCommit, Efforts: setup.Efforts,
		Series: setup.Series, Gate: setup.Gate,
		ViolationsBefore: violationsBefore, ArchitectureTests: cfg.ArchitectureTests,
	}}
}

func traceLimits(limits map[string]telemetry.Limit) map[string]trace.Limit {
	copied := map[string]trace.Limit{}
	for role, limit := range limits {
		copied[role] = trace.Limit{MaxSteps: limit.MaxSteps, MaxTokens: limit.MaxTokens, TimeoutSeconds: limit.TimeoutSeconds}
	}
	return copied
}

func traceEvaluation(quality evaluation.Quality) trace.Evaluation {
	return trace.Evaluation{
		BuildOK: quality.BuildOK, CompilerErrors: quality.CompilerErrors,
		FullSuite: quality.FullSuite, TestsRun: quality.TestsRun, TestsPassed: quality.TestsPassed,
		TestsFailed: quality.TestsFailed, TestErrors: quality.TestErrors, TestsSkipped: quality.TestsSkipped,
		HiddenTests: quality.HiddenTests, HiddenTestsRun: quality.HiddenTestsRun, HiddenTestsFailed: quality.HiddenTestsFailed,
		ArchitectureTestsRun: quality.ArchitectureTestsRun, ArchitectureTestsFailed: quality.ArchitectureTestsFailed,
		ArchitectureChecked: quality.ArchitectureChecked, ViolationsBefore: quality.ViolationsBefore,
		ViolationsAfter: quality.ViolationsAfter, NewViolations: quality.NewViolations,
		ChangedFiles: quality.ChangedFiles, PlannedFiles: quality.PlannedFiles,
		UnplannedEdits: quality.UnplannedEdits, UnplannedNew: quality.UnplannedNew,
		Problem: quality.Problem, Seconds: quality.Seconds,
		Properties: quality.Properties, Solved: quality.Solved, Labels: quality.Labels,
	}
}

func traceRunEnded(record telemetry.TaskRecord) trace.RunEnded {
	return trace.RunEnded{
		Success: record.Success, Status: record.Status, Problem: record.Problem,
		Seconds: record.Seconds, Steps: record.Steps, RepairRounds: record.RepairRounds,
		Tokens: trace.Tokens{Input: record.Tokens.Input, Cached: record.Tokens.Cached, Output: record.Tokens.Output, Total: record.Tokens.Total},
		Architecture: trace.GateComparison{GateCompared: record.Architecture.GateCompared,
			GateFalsePositives: record.Architecture.GateFalsePositives, GateMisses: record.Architecture.GateMisses},
	}
}
