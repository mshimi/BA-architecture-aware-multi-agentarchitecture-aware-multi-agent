package sources

import (
	"multi_agent/internal/repositoryintelligence/internal/java/build"
	"multi_agent/internal/repositoryintelligence/internal/java/syntax"
)

// ReadTests parses every .java file in the project's test roots.
func ReadTests(project build.Project) ([]syntax.File, error) {
	return readRoots(project, project.TestRoots)
}
