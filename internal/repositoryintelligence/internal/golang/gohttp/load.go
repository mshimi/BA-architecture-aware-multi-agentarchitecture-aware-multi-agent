package gohttp

import (
	"context"

	"multi_agent/internal/repositoryintelligence/internal/golang/gomod"
	"multi_agent/internal/repositoryintelligence/internal/golang/loader"
)

// Load reads, parses and type-checks a Go project and prepares its code
// facts. The gomodules analyzer uses it too.
func Load(ctx context.Context, projectPath string) (*Code, error) {
	project, err := gomod.Read(projectPath)
	if err != nil {
		return nil, err
	}
	if err := ctx.Err(); err != nil {
		return nil, err
	}
	program, err := loader.Load(project)
	if err != nil {
		return nil, err
	}
	return NewCode(program), nil
}
