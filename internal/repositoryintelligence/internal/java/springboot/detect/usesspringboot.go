package detect

import (
	"multi_agent/internal/repositoryintelligence/internal/java/build"
)

// UsesSpringBoot is true if the project inherits from the Spring Boot
// parent, depends on a Spring Boot library, or applies the Spring Boot build
// plugin. Only the build files are looked at.
func UsesSpringBoot(project build.Project) bool {
	if project.Parent.Artifact == "spring-boot-starter-parent" {
		return true
	}
	for _, dependency := range project.Dependencies {
		if dependency.Group == "org.springframework.boot" {
			return true
		}
	}
	for _, plugin := range project.Plugins {
		// Maven: spring-boot-maven-plugin. Gradle: plugin id org.springframework.boot.
		if plugin.Artifact == "spring-boot-maven-plugin" || plugin.Artifact == "org.springframework.boot" {
			return true
		}
	}
	return false
}
