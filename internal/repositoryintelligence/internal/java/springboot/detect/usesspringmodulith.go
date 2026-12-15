package detect

import (
	"multi_agent/internal/repositoryintelligence/internal/java/build"
)

// UsesSpringModulith is true if the project depends on a Spring Modulith
// library. A Spring Modulith BOM alone is not enough, because it only
// manages versions and does not add the library.
func UsesSpringModulith(project build.Project) bool {
	for _, dependency := range project.Dependencies {
		if dependency.Group == "org.springframework.modulith" {
			return true
		}
	}
	return false
}
