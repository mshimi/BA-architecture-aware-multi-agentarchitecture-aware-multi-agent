package config

import (
	"testing"

	"multi_agent/internal/repositoryintelligence/internal/java/build"
	"multi_agent/internal/repositoryintelligence/internal/java/springmodulith/fixtures"
)

func TestPropertiesValue(t *testing.T) {
	text := `# comment
server.port=8080
! another comment
spring.modulith.detection-strategy = explicitly-annotated
spring.modulith.other: x
`
	if got := propertiesValue(text, Property); got != "explicitly-annotated" {
		t.Errorf("value = %q", got)
	}
	if got := propertiesValue(text, "spring.modulith.other"); got != "x" {
		t.Errorf("colon form: value = %q", got)
	}
	if got := propertiesValue(text, "missing"); got != "" {
		t.Errorf("missing key: value = %q", got)
	}
}

func TestYamlValue(t *testing.T) {
	nested := `server:
  port: 8080
spring:
  datasource:
    url: jdbc:postgresql://localhost/db
  modulith:
    events:
      republish: true
    detection-strategy: "explicitly-annotated"  # relax checks
`
	if got := yamlValue(nested, Property); got != "explicitly-annotated" {
		t.Errorf("nested: value = %q", got)
	}

	flat := "spring.modulith.detection-strategy: direct-sub-packages\n"
	if got := yamlValue(flat, Property); got != "direct-sub-packages" {
		t.Errorf("flat: value = %q", got)
	}

	// A key with the same name under another parent must not match.
	other := `other:
  modulith:
    detection-strategy: explicitly-annotated
`
	if got := yamlValue(other, Property); got != "" {
		t.Errorf("wrong parent: value = %q", got)
	}
}

func TestReadDetectionStrategy(t *testing.T) {
	dir := t.TempDir()
	project := build.Project{Root: dir, SourceRoots: []string{"src/main/java"}}

	strategy, file := readDetectionStrategy(project)
	if strategy != StrategyDirectSubPackages || file != "" {
		t.Errorf("without config: %q from %q, want the default", strategy, file)
	}

	fixtures.WriteFile(t, dir, "src/main/resources/application.yml", "spring:\n  modulith:\n    detection-strategy: explicitly-annotated\n")
	strategy, file = readDetectionStrategy(project)
	if strategy != StrategyExplicitlyAnnotated || file != "src/main/resources/application.yml" {
		t.Errorf("with yml: %q from %q", strategy, file)
	}
}
