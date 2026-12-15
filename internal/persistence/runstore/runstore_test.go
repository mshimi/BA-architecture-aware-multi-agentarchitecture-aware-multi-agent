package runstore

import (
	"encoding/json"
	"os"
	"path/filepath"
	"strings"
	"testing"

	"multi_agent/internal/agents"
	"multi_agent/internal/llm"
	"multi_agent/internal/orchestration"
)

func TestSaveAndLoad(t *testing.T) {
	folder := t.TempDir()
	store := New(filepath.Join(folder, "runs"))
	run := orchestration.Run{
		ID:     "20261007-120000.000",
		Plan:   orchestration.ExecutionPlan{Summary: "Move payment.", Tasks: []orchestration.PlannedTask{{ID: "T1", Role: "coder", Goal: "Move it."}}},
		Status: orchestration.RunSucceeded,
		Tasks: []orchestration.TaskRun{{ID: "T1", Role: "coder", State: orchestration.TaskSucceeded, Attempts: 1, Outcome: &agents.Outcome{
			TaskID: "T1", Status: agents.StatusFinished, Result: json.RawMessage(`{"status":"done"}`), Steps: 4,
			Messages: []llm.Message{{Role: llm.RoleUser, Text: "Task: Move it."}},
		}}},
	}
	if err := store.Save(run); err != nil {
		t.Fatal(err)
	}
	// Saving again overwrites.
	if err := store.Save(run); err != nil {
		t.Fatal(err)
	}

	loaded, err := store.Load(run.ID)
	var result struct{ Status string }
	if err == nil {
		err = json.Unmarshal(loaded.Tasks[0].Outcome.Result, &result) // the file has it indented
	}
	if err != nil || loaded.Plan.Summary != "Move payment." || loaded.Tasks[0].Outcome.Steps != 4 || result.Status != "done" {
		t.Fatalf("got %+v %v", loaded, err)
	}
	if loaded.Tasks[0].Outcome.Messages != nil {
		t.Error("the conversation is not part of run.json")
	}
	messages, err := os.ReadFile(filepath.Join(folder, "runs", run.ID, "T1.messages.json"))
	if err != nil || !strings.Contains(string(messages), "Task: Move it.") {
		t.Errorf("the conversation file: %s %v", messages, err)
	}
	if _, err := os.Stat(filepath.Join(folder, "runs", run.ID, "run.json.tmp")); err == nil {
		t.Error("the temporary file is left")
	}
}
