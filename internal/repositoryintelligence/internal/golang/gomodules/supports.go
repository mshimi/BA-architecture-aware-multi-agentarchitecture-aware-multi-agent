package gomodules

import (
	"context"
	"errors"

	"multi_agent/internal/repositoryintelligence/internal/golang/gomod"
	"multi_agent/internal/repositoryintelligence/internal/golang/gomodules/discovery"
)

// Supports reports whether the project is a Go project with at least one
// module. A Go project without modules is left to the "go" analyzer.
func (a *Analyzer) Supports(ctx context.Context, projectPath string) (bool, error) {
	project, err := gomod.Read(projectPath)
	if errors.Is(err, gomod.ErrNoGoProject) {
		return false, nil
	}
	if err != nil {
		return false, err
	}
	return len(discovery.ModuleDirs(project)) > 0, nil
}
