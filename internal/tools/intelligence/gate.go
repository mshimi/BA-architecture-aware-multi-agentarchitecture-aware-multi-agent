package intelligence

import (
	"context"

	ri "multi_agent/internal/repositoryintelligence"
	"multi_agent/internal/tools"
)

// Gate checks the module rules for the engine: the violations now, as
// "kind: source → target: message" lines, sorted (the form of the
// evaluation's ViolationsBefore and ViolationsAfter), and the difference
// to the snapshot at the start of the run, in cyclic edges and other
// broken rules (tools.GateResult).
type Gate struct {
	Repo ri.RepositoryIntelligence

	// Before is the snapshot when the run started: one for the whole run,
	// so that a violation the first coder introduced is still "introduced"
	// for the coder of the repair.
	Before Snapshot
}

// Violations returns the broken module rules now, one line each. The
// Repository Intelligence analyzes the project again first when files
// changed.
func (g Gate) Violations(ctx context.Context) ([]string, error) {
	snapshot, err := g.Snapshot(ctx)
	if err != nil {
		return nil, err
	}
	return snapshot.Lines, nil
}

// Check is the gate's check after a write or on an explicit query: the
// snapshot now, compared with the run's start.
func (g Gate) Check(ctx context.Context) (tools.GateResult, error) {
	now, err := g.Snapshot(ctx)
	if err != nil {
		return tools.GateResult{}, err
	}
	return tools.GateResult{
		Violations: now.Lines,
		Groups:     now.Groups,
		Edges:      diff(g.Before.Edges, now.Edges),
		Rules:      diff(g.Before.Rules, now.Rules),
	}, nil
}
