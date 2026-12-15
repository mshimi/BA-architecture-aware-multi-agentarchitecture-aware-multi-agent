package gohttp

import (
	"context"
	"errors"

	"multi_agent/internal/repositoryintelligence/internal/golang/gomod"
)

// Supports reports whether the folder is a Go project: it has a go.mod or
// a go.work.
func (a *Analyzer) Supports(ctx context.Context, projectPath string) (bool, error) {
	_, err := gomod.Read(projectPath)
	if errors.Is(err, gomod.ErrNoGoProject) {
		return false, nil
	}
	return err == nil, err
}
