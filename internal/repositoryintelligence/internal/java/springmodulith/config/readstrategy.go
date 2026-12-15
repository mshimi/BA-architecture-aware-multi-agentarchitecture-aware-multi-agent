package config

import (
	"os"
	"path/filepath"
	"strings"

	"multi_agent/internal/repositoryintelligence/internal/java/build"
	"multi_agent/internal/repositoryintelligence/internal/java/springboot/properties"
)

// readDetectionStrategy returns the configured detection strategy and the
// file it was found in. Without a setting it returns the default strategy
// and an empty file.
//
// Only the main configuration files are read; profile-specific files such
// as application-dev.properties and environment variables are not.
func readDetectionStrategy(project build.Project) (strategy string, file string) {
	for _, sourceRoot := range project.SourceRoots {
		// src/main/java -> src/main/resources
		resources := strings.TrimSuffix(sourceRoot, "java") + "resources"

		for _, name := range properties.ConfigFiles {
			relative := resources + "/" + name
			data, err := os.ReadFile(filepath.Join(project.Root, relative))
			if err != nil {
				continue
			}

			value := ""
			if strings.HasSuffix(name, ".properties") {
				value = propertiesValue(string(data), Property)
			} else {
				value = yamlValue(string(data), Property)
			}
			if value != "" {
				return value, relative
			}
		}
	}
	return StrategyDirectSubPackages, ""
}

// propertiesValue returns the value of key in a .properties file:
// "key=value" or "key: value"; "" when it is not set.
func propertiesValue(text, key string) string {
	value, _ := properties.ValueInProperties(text, key)
	return value
}

// yamlValue returns the value of a dotted key in a YAML file, nested or
// flat; "" when it is not set.
func yamlValue(text, key string) string {
	value, _ := properties.ValueInYAML(text, key)
	return value
}
