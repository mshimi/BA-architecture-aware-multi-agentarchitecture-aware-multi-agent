package gomodules

import (
	"context"

	"multi_agent/internal/repositoryintelligence/internal/golang/gohttp"
	"multi_agent/internal/repositoryintelligence/internal/golang/gomodules/discovery"
	"multi_agent/internal/repositoryintelligence/internal/golang/gomodules/violations"
	"multi_agent/internal/repositoryintelligence/internal/model"
)

// Analyze loads the program and reads its modules.
func (a *Analyzer) Analyze(ctx context.Context, projectPath string) (model.Knowledge, error) {
	result, err := analyze(ctx, projectPath)
	if err != nil {
		return nil, err
	}
	return result, nil
}

func analyze(ctx context.Context, projectPath string) (knowledge, error) {
	code, err := gohttp.Load(ctx, projectPath)
	if err != nil {
		return knowledge{}, err
	}
	modules := discovery.Read(code.Program())
	return knowledge{Code: code, modules: modules, violations: violations.Find(modules)}, nil
}
