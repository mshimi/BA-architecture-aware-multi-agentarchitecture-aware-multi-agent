// Package runstore saves runs of the orchestrator as JSON files:
//
//	<folder>/<run ID>/run.json             the plan, the state of every task, results and counts
//	<folder>/<run ID>/<task ID>.messages.json  the conversation of each task that ran
//
// The files are written again after every change, so a run that stops
// halfway can still be read.
package runstore

import (
	"encoding/json"
	"fmt"
	"os"
	"path/filepath"

	"multi_agent/internal/orchestration"
)

// Store writes runs into a folder. It implements orchestration.Store.
type Store struct {
	folder string
}

// New creates a store that writes into folder; the folder is created when
// the first run is saved.
func New(folder string) *Store {
	return &Store{folder: folder}
}

// Save writes the run and the conversations of its tasks.
func (s *Store) Save(run orchestration.Run) error {
	folder := filepath.Join(s.folder, run.ID)
	if err := os.MkdirAll(folder, 0o755); err != nil {
		return err
	}
	if err := writeJSON(filepath.Join(folder, "run.json"), run); err != nil {
		return err
	}
	for _, task := range run.Tasks {
		if task.Outcome == nil || len(task.Outcome.Messages) == 0 {
			continue
		}
		if err := writeJSON(filepath.Join(folder, task.ID+".messages.json"), task.Outcome.Messages); err != nil {
			return err
		}
	}
	return nil
}

// Load reads a saved run, without the conversations.
func (s *Store) Load(runID string) (orchestration.Run, error) {
	var run orchestration.Run
	content, err := os.ReadFile(filepath.Join(s.folder, runID, "run.json"))
	if err != nil {
		return run, err
	}
	if err := json.Unmarshal(content, &run); err != nil {
		return run, fmt.Errorf("%s is not a saved run: %w", runID, err)
	}
	return run, nil
}

// writeJSON writes a value as indented JSON. It writes a temporary file
// first and renames it, so a reader never sees half a file.
func writeJSON(path string, value any) error {
	content, err := json.MarshalIndent(value, "", "  ")
	if err != nil {
		return err
	}
	if err := os.WriteFile(path+".tmp", content, 0o644); err != nil {
		return err
	}
	return os.Rename(path+".tmp", path)
}
