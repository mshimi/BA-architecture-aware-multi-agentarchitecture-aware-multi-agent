package build

import (
	"encoding/xml"
	"fmt"
	"os"
	"strings"
)

// pomFile mirrors the parts of a pom.xml that we read.
type pomFile struct {
	GroupID      string          `xml:"groupId"`
	ArtifactID   string          `xml:"artifactId"`
	Version      string          `xml:"version"`
	Parent       pomDependency   `xml:"parent"`
	Properties   pomProperties   `xml:"properties"`
	Modules      []string        `xml:"modules>module"`
	Dependencies []pomDependency `xml:"dependencies>dependency"`
	Managed      []pomDependency `xml:"dependencyManagement>dependencies>dependency"`
	Plugins      []pomPlugin     `xml:"build>plugins>plugin"`
}

type pomDependency struct {
	GroupID    string `xml:"groupId"`
	ArtifactID string `xml:"artifactId"`
	Version    string `xml:"version"`
	Scope      string `xml:"scope"`
}

type pomPlugin struct {
	GroupID       string           `xml:"groupId"`
	ArtifactID    string           `xml:"artifactId"`
	Version       string           `xml:"version"`
	Configuration pomConfiguration `xml:"configuration"`
}

// pomConfiguration holds the compiler plugin settings we care about.
type pomConfiguration struct {
	Release string `xml:"release"`
	Source  string `xml:"source"`
}

// pomProperties collects every element inside <properties>, whatever its name.
type pomProperties struct {
	Entries []pomProperty `xml:",any"`
}

type pomProperty struct {
	XMLName xml.Name
	Value   string `xml:",chardata"`
}

// readMaven fills project from the pom.xml at path.
func readMaven(project *Project, path string) error {
	data, err := os.ReadFile(path)
	if err != nil {
		return err
	}
	var pom pomFile
	if err := xml.Unmarshal(data, &pom); err != nil {
		return fmt.Errorf("parse %s: %w", path, err)
	}

	// groupId and version are inherited from the parent when missing.
	groupID := pom.GroupID
	if groupID == "" {
		groupID = pom.Parent.GroupID
	}
	version := pom.Version
	if version == "" {
		version = pom.Parent.Version
	}

	// Properties used to resolve ${...} placeholders.
	properties := map[string]string{}
	for _, p := range pom.Properties.Entries {
		properties[p.XMLName.Local] = strings.TrimSpace(p.Value)
	}
	properties["project.groupId"] = groupID
	properties["project.artifactId"] = pom.ArtifactID
	properties["project.version"] = version
	properties["project.parent.version"] = pom.Parent.Version

	project.GroupID = resolveProperties(groupID, properties)
	project.ArtifactID = resolveProperties(pom.ArtifactID, properties)
	project.Version = resolveProperties(version, properties)
	project.Parent = toDependency(pom.Parent, properties)
	project.Modules = pom.Modules
	project.JavaVersion = mavenJavaVersion(pom, properties)

	for _, d := range pom.Dependencies {
		dependency := toDependency(d, properties)
		if dependency.Scope == "" {
			dependency.Scope = "compile" // Maven's default scope
		}
		project.Dependencies = append(project.Dependencies, dependency)
	}
	for _, d := range pom.Managed {
		project.ManagedDependencies = append(project.ManagedDependencies, toDependency(d, properties))
	}
	for _, p := range pom.Plugins {
		project.Plugins = append(project.Plugins, Dependency{
			Group:    resolveProperties(p.GroupID, properties),
			Artifact: resolveProperties(p.ArtifactID, properties),
			Version:  resolveProperties(p.Version, properties),
		})
	}
	return nil
}

func toDependency(d pomDependency, properties map[string]string) Dependency {
	return Dependency{
		Group:    resolveProperties(d.GroupID, properties),
		Artifact: resolveProperties(d.ArtifactID, properties),
		Version:  resolveProperties(d.Version, properties),
		Scope:    resolveProperties(d.Scope, properties),
	}
}

// mavenJavaVersion returns the Java version from the usual places, in the
// order Maven gives them priority.
func mavenJavaVersion(pom pomFile, properties map[string]string) string {
	compilerRelease := ""
	compilerSource := ""
	for _, p := range pom.Plugins {
		if p.ArtifactID == "maven-compiler-plugin" {
			compilerRelease = p.Configuration.Release
			compilerSource = p.Configuration.Source
		}
	}

	candidates := []string{
		properties["maven.compiler.release"],
		compilerRelease,
		properties["java.version"], // set by spring-boot-starter-parent users
		properties["maven.compiler.source"],
		compilerSource,
	}
	for _, c := range candidates {
		if c != "" {
			return resolveProperties(c, properties)
		}
	}
	return ""
}

// resolveProperties replaces ${name} placeholders with property values.
// Unknown placeholders are left as they are.
func resolveProperties(value string, properties map[string]string) string {
	value = strings.TrimSpace(value)

	// A property may refer to another property, so repeat a few times.
	for range 10 {
		start := strings.Index(value, "${")
		if start == -1 {
			break
		}
		length := strings.Index(value[start:], "}")
		if length == -1 {
			break
		}
		name := value[start+2 : start+length]
		replacement, ok := properties[name]
		if !ok {
			break
		}
		value = value[:start] + replacement + value[start+length+1:]
	}
	return value
}
