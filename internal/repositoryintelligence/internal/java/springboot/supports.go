package springboot

import (
	"context"

	"multi_agent/internal/repositoryintelligence/internal/java/build"
	"multi_agent/internal/repositoryintelligence/internal/java/springboot/detect"
)

// Supports reports whether the project uses Spring Boot.
func (a *Analyzer) Supports(ctx context.Context, projectPath string) (bool, error) {
	project, err := build.ReadProject(projectPath)
	if err != nil {
		return false, err
	}
	return detect.UsesSpringBoot(project), nil
}
