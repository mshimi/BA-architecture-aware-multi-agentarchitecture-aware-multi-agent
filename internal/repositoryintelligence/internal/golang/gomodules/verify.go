package gomodules

import (
	"context"

	"multi_agent/internal/repositoryintelligence/internal/model"
)

// Verify checks the module rules on the current sources.
func (a *Analyzer) Verify(ctx context.Context, projectPath string) ([]model.Violation, error) {
	result, err := analyze(ctx, projectPath)
	if err != nil {
		return nil, err
	}
	return toModelViolations(result.violations), nil
}
