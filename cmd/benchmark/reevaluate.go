package main

import (
	"context"
	"encoding/json"
	"fmt"
	"os"
	"path/filepath"
	"time"

	"multi_agent/internal/benchmark"
	"multi_agent/internal/evaluation"
	"multi_agent/internal/repositoryintelligence"
	"multi_agent/internal/telemetry"
	"multi_agent/internal/tools"
)

// reEvaluate evaluates a finished run's change again: the same diff on a
// freshly prepared copy of the task, a new evaluation, and a new telemetry
// record that keeps the old run's tokens, time and trace and names the
// run it re-evaluates. The old record is marked superseded. For the
// adjudication of a run whose evaluation the infrastructure spoiled: the
// team never runs again.
func reEvaluate(ctx context.Context, project benchmark.Project, tasks []benchmark.Task, runs, runID, source, work string) error {
	path := filepath.Join(runs, "telemetry.jsonl")
	records, err := telemetry.ReadJSONLines(path)
	if err != nil {
		return err
	}
	old, err := findRecord(records, runID)
	if err != nil {
		return err
	}
	if old.Superseded != "" {
		return fmt.Errorf("run %s was superseded by %s already", runID, old.Superseded)
	}
	if old.Setup.Task == "" {
		return fmt.Errorf("run %s does not name its benchmark task", runID)
	}
	task, err := benchmark.Find(tasks, old.Setup.Task)
	if err != nil {
		return err
	}

	dest := filepath.Join(work, runID+"-reevaluate")
	if err := benchmark.Prepare(ctx, project, task, source, dest); err != nil {
		return err
	}
	workspace, err := tools.NewWorkspace(dest)
	if err != nil {
		return err
	}
	repo := repositoryintelligence.New(dest)
	if _, err := repo.Initialize(ctx); err != nil {
		return err
	}
	evaluator := evaluation.Evaluator{
		Workspace: workspace, Repo: repo, TestTimeout: 30 * time.Minute,
		HiddenTests:       filepath.Join(task.Folder, task.HiddenTests),
		ArchitectureTests: old.Setup.ArchitectureTests,
		SkipFullSuite:     old.Quality != nil && !old.Quality.FullSuite,
		Task:              &task,
	}
	// The violations before the team's change: the prepared task, as the
	// run's own snapshot was.
	before, _ := evaluator.Violations(ctx)

	diff := filepath.Join(runs, "task-"+runID, "diff.patch")
	if err := benchmark.ApplyPatch(ctx, dest, diff); err != nil {
		return fmt.Errorf("the run's change does not apply to the prepared task: %w", err)
	}
	quality := evaluator.Evaluate(ctx, before, nil)
	quality.Solved, quality.Labels = evaluation.Verdict(quality, old.Status == "done")

	fresh := copyForReEvaluation(old, quality, time.Now().Format("20060102-150405"))
	if err := (telemetry.JSONLines{Path: path}).Record(fresh); err != nil {
		return err
	}
	if err := telemetry.MarkSuperseded(path, runID, fresh.TaskID); err != nil {
		return err
	}
	folder := filepath.Join(runs, "task-"+fresh.TaskID)
	if err := os.MkdirAll(folder, 0o755); err != nil {
		return err
	}
	content, _ := json.MarshalIndent(fresh, "", "  ")
	if err := os.WriteFile(filepath.Join(folder, "telemetry.json"), content, 0o644); err != nil {
		return err
	}
	patch, err := os.ReadFile(diff)
	if err == nil {
		err = os.WriteFile(filepath.Join(folder, "diff.patch"), patch, 0o644)
	}
	if err != nil {
		return err
	}
	fmt.Printf("re-evaluated %s as %s: success %v, solved %s\n", runID, fresh.TaskID, fresh.Success, solvedText(quality.Solved))
	return nil
}

// copyForReEvaluation is the new record: the old run with a fresh id, the
// new quality and the success it gives, and the link to the old run. The
// plan's figures (planned and unplanned files) stay the old evaluation's,
// because the plan did not change.
func copyForReEvaluation(old telemetry.TaskRecord, quality evaluation.Quality, newID string) telemetry.TaskRecord {
	fresh := old
	fresh.TaskID = newID
	fresh.ReEvaluates = old.TaskID
	fresh.Superseded = ""
	if old.Quality != nil {
		quality.PlannedFiles = old.Quality.PlannedFiles
		quality.UnplannedEdits = old.Quality.UnplannedEdits
		quality.UnplannedNew = old.Quality.UnplannedNew
	}
	fresh.Quality = &quality
	fresh.Success = old.Status == "done" && quality.Passed()
	return fresh
}

func findRecord(records []telemetry.TaskRecord, id string) (telemetry.TaskRecord, error) {
	for _, record := range records {
		if record.TaskID == id {
			return record, nil
		}
	}
	return telemetry.TaskRecord{}, fmt.Errorf("no run %s in the telemetry", id)
}

func solvedText(solved *bool) string {
	if solved == nil {
		return "undecided"
	}
	return fmt.Sprint(*solved)
}
