package properties

import (
	"os"
	"path/filepath"
	"strings"

	"multi_agent/internal/repositoryintelligence/internal/java/build"
)

// ConfigFiles are the files Spring Boot reads its properties from, in the
// resources folder next to each source root, in the order Spring Boot
// gives them priority within one folder.
var ConfigFiles = []string{"application.properties", "application.yml", "application.yaml"}

// Read reads the configuration files of a project.
func Read(project build.Project) Properties {
	var properties Properties
	for _, sourceRoot := range project.SourceRoots {
		resources := strings.TrimSuffix(sourceRoot, "java") + "resources"
		for _, name := range ConfigFiles {
			data, err := os.ReadFile(filepath.Join(project.Root, resources, name))
			if err != nil {
				continue
			}
			properties.files = append(properties.files, propertyFile{text: string(data), yaml: !strings.HasSuffix(name, ".properties")})
		}
	}
	return properties
}
