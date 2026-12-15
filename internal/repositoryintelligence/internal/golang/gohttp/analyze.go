package gohttp

import (
	"context"

	"multi_agent/internal/repositoryintelligence/internal/model"
)

// Analyze loads the program and finds its endpoints.
func (a *Analyzer) Analyze(ctx context.Context, projectPath string) (model.Knowledge, error) {
	code, err := Load(ctx, projectPath)
	if err != nil {
		return nil, err
	}
	return knowledge{Code: code}, nil
}
