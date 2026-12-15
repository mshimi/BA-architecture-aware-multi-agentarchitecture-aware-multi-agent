package springmodulith

import (
	"context"

	"multi_agent/internal/repositoryintelligence/internal/java/build"
	"multi_agent/internal/repositoryintelligence/internal/java/sources"
	"multi_agent/internal/repositoryintelligence/internal/java/springboot/detect"
	"multi_agent/internal/repositoryintelligence/internal/java/springmodulith/config"
	"multi_agent/internal/repositoryintelligence/internal/java/springmodulith/discovery"
)

// Supports reports whether the project is a Spring Modulith project: it
// uses Spring Boot and Spring Modulith, and really defines modules.
//
// A project that has Spring Modulith as a dependency but no modules (for
// example explicitly-annotated detection without any annotated package) is
// not a modulith. It is left to the next analyzer, which treats it as a
// Spring Boot monolith.
func (a *Analyzer) Supports(ctx context.Context, projectPath string) (bool, error) {
	project, err := build.ReadProject(projectPath)
	if err != nil {
		return false, err
	}
	if !detect.UsesSpringBoot(project) || !detect.UsesSpringModulith(project) {
		return false, nil
	}
	return definesModules(ctx, projectPath)
}

// definesModules is true when the configured detection strategy finds at
// least one module.
func definesModules(ctx context.Context, projectPath string) (bool, error) {
	project, err := config.Detect(ctx, projectPath)
	if err != nil {
		// No usable application class. Not a modulith we can analyze; the
		// next analyzer will report the problem.
		return false, nil
	}
	files, err := sources.Read(project.Java)
	if err != nil {
		return false, err
	}
	modules := discovery.BasePackages(project.BasePackage, project.EffectiveStrategy(), files)
	return len(modules) > 0, nil
}
