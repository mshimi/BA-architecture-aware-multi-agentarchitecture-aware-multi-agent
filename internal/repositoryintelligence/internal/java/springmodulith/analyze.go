package springmodulith

import (
	"context"
	"fmt"

	"multi_agent/internal/repositoryintelligence/internal/java/sources"
	"multi_agent/internal/repositoryintelligence/internal/java/springboot"
	"multi_agent/internal/repositoryintelligence/internal/java/springboot/endpoints"
	"multi_agent/internal/repositoryintelligence/internal/java/springboot/properties"
	"multi_agent/internal/repositoryintelligence/internal/java/springmodulith/appmodule"
	"multi_agent/internal/repositoryintelligence/internal/java/springmodulith/config"
	"multi_agent/internal/repositoryintelligence/internal/java/springmodulith/discovery"
	"multi_agent/internal/repositoryintelligence/internal/java/springmodulith/violations"
	"multi_agent/internal/repositoryintelligence/internal/java/syntax"
	"multi_agent/internal/repositoryintelligence/internal/model"
)

// Analyze reads the Java sources and applies the Spring Modulith conventions.
func (a *Analyzer) Analyze(ctx context.Context, projectPath string) (model.Knowledge, error) {
	result, err := analyze(ctx, projectPath)
	if err != nil {
		return nil, err
	}
	return result, nil
}

// analyze runs all steps on the project:
// build files -> application class -> configuration -> sources -> modules
// -> violations.
func analyze(ctx context.Context, projectPath string) (knowledge, error) {
	project, err := config.Detect(ctx, projectPath)
	if err != nil {
		return knowledge{}, err
	}

	if err := ctx.Err(); err != nil {
		return knowledge{}, err
	}
	files, err := sources.Read(project.Java)
	if err != nil {
		return knowledge{}, err
	}

	var warnings []string
	strategy := project.EffectiveStrategy()
	if project.DetectionStrategy != strategy {
		// A custom strategy is a Java class; we cannot run it.
		warnings = append(warnings, fmt.Sprintf(
			"%s sets %s to the custom class %s, which cannot be applied without running Java; the default strategy %s is used instead",
			project.DetectionStrategyFile, config.Property, project.DetectionStrategy, config.StrategyDirectSubPackages))
	}

	if warning := versionWarning(project.SpringModulithVersion); warning != "" {
		warnings = append(warnings, warning)
	}

	modules := discovery.Read(project.BasePackage, strategy, files)
	properties := properties.Read(project.Java)
	for i := range modules {
		modules[i].Endpoints = endpoints.Resolve(modules[i].Endpoints, properties)
	}
	violations := violations.Find(modules)

	if strategy == config.StrategyExplicitlyAnnotated {
		warnings = append(warnings, explicitStrategyWarning(project, modules, files))
	}

	return knowledge{
		Code:       springboot.NewCode(project.Application, files),
		project:    project,
		modules:    modules,
		violations: violations,
		warnings:   warnings,
	}, nil
}

// explicitStrategyWarning explains what the explicitly-annotated strategy
// hides: it compares the result with the default strategy, so a project
// that switched its module checks off still shows its real state.
func explicitStrategyWarning(project config.Project, modules []appmodule.Module, files []syntax.File) string {
	defaultModules := discovery.Read(project.BasePackage, config.StrategyDirectSubPackages, files)
	defaultViolations := violations.Find(defaultModules)

	return fmt.Sprintf(
		"%s sets %s=%s: only packages annotated with @ApplicationModule are modules, so %d module(s) are checked. "+
			"With the default strategy %s there would be %d module(s) and %d violation(s).",
		project.DetectionStrategyFile, config.Property, config.StrategyExplicitlyAnnotated, len(modules),
		config.StrategyDirectSubPackages, len(defaultModules), len(defaultViolations))
}
