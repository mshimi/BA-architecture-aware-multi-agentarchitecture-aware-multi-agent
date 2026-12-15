package springboot

import (
	"context"

	"multi_agent/internal/repositoryintelligence/internal/model"
)

// Verify returns no violations: a monolith has no module rules.
func (a *Analyzer) Verify(ctx context.Context, projectPath string) ([]model.Violation, error) {
	return []model.Violation{}, nil
}
