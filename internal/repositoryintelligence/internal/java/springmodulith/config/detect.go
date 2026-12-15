package config

import (
	"context"

	"multi_agent/internal/repositoryintelligence/internal/java/build"
	"multi_agent/internal/repositoryintelligence/internal/java/springboot/detect"
)

// Detect finds the Spring Boot application and reads the Spring Modulith
// settings.
func Detect(ctx context.Context, projectPath string) (Project, error) {
	application, err := detect.Detect(projectPath)
	if err != nil {
		return Project{}, err
	}

	strategy, strategyFile := readDetectionStrategy(application.Java)

	return Project{
		Application:           application,
		SpringModulithVersion: springModulithVersion(application.Java),
		DetectionStrategy:     strategy,
		DetectionStrategyFile: strategyFile,
	}, nil
}

// springModulithVersion looks in the dependencies and the managed
// dependencies (the Spring Modulith BOM) of the build file.
func springModulithVersion(project build.Project) string {
	for _, dependency := range project.Dependencies {
		if dependency.Group == "org.springframework.modulith" && dependency.Version != "" {
			return dependency.Version
		}
	}
	for _, managed := range project.ManagedDependencies {
		if managed.Artifact == "spring-modulith-bom" {
			return managed.Version
		}
	}
	return ""
}
