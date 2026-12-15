package springmodulith

import (
	"context"

	"multi_agent/internal/repositoryintelligence/internal/model"
)

// Verify checks the module rules (cycles, internal access, allowed
// dependencies) on the current sources and returns the violations.
// It reads the whole project again, so it sees the latest changes.
func (a *Analyzer) Verify(ctx context.Context, projectPath string) ([]model.Violation, error) {
	result, err := analyze(ctx, projectPath)
	if err != nil {
		return nil, err
	}
	return toModelViolations(result.violations), nil
}
