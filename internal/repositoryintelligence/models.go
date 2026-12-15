package repositoryintelligence

import (
	"time"
)

// ContextMode says what a TaskContext was built from. The baseline
// condition of the experiment gets no TaskContext at all (see the manager).
type ContextMode string

// ModeArchitecture: the TaskContext is built from the module architecture
// (modules, named interfaces, dependencies, constraints) and the symbol
// index.
const ModeArchitecture ContextMode = "architecture"

// State describes how usable the stored knowledge is.
type State string

const (
	StateInitializing       State = "initializing"
	StateReady              State = "ready"
	StateStale              State = "stale" // files changed since the analysis; Synchronize makes it ready
	StateBlockedByBuild     State = "blocked_by_build"
	StateUnsupportedProject State = "unsupported_project"
)

// Status is the result of Lifecycle.Status.
type Status struct {
	State      State
	SnapshotID string // identifies the analyzed repository state
	Message    string // human readable detail, e.g. the build error
}

// InitResult is the result of Lifecycle.Initialize.
type InitResult struct {
	SnapshotID string
	Analyzer   string // name of the analyzer that was chosen
	Modules    int
	Violations int
	Warnings   []string // caveats from the analyzer, e.g. module checks switched off
	Duration   time.Duration
}

// SyncResult is the result of Lifecycle.Synchronize.
type SyncResult struct {
	SnapshotID string        // the current snapshot: the new one when Reanalyzed
	Reanalyzed bool          // files had changed, so the project was analyzed again
	Duration   time.Duration // of the analysis; zero when nothing was done
}
