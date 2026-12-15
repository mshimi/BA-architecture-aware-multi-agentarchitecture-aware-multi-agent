package config

import (
	"multi_agent/internal/repositoryintelligence/internal/java/springboot/detect"
)

// Project describes a detected Spring Boot + Spring Modulith project.
type Project struct {
	// Application is the Spring Boot part: build files, application class,
	// base package. Its fields can be used directly, e.g. project.BasePackage.
	detect.Application

	SpringModulithVersion string // empty if not declared in the project's own build file

	// DetectionStrategy is spring.modulith.detection-strategy from the
	// application configuration, or the default "direct-sub-packages".
	DetectionStrategy     string
	DetectionStrategyFile string // where it was set; empty for the default
}
