package build

import (
	"os"
	"path/filepath"
	"regexp"
	"strings"
)

// Gradle build files are programs (Groovy or Kotlin), not data. We read only
// the common, simple forms line by line and skip everything else.
var (
	// implementation 'g:a:v'   implementation("g:a")   implementation platform("g:a:v")
	gradleDependency = regexp.MustCompile(`^(\w+)\s*\(?\s*(platform\(\s*)?["']([^"']+)["']`)

	// id 'org.springframework.boot' version '3.3.0'   id("java")
	gradlePlugin = regexp.MustCompile(`^id\s*\(?\s*["']([^"']+)["']\s*\)?(?:\s*version\s*["']([^"']+)["'])?`)

	// mavenBom "org.springframework.modulith:spring-modulith-bom:1.2.0"
	gradleMavenBom = regexp.MustCompile(`mavenBom\s*\(?\s*["']([^"']+)["']`)

	// group = 'com.shop'   version = "1.0"
	gradleAssignment = regexp.MustCompile(`^(group|version)\s*=\s*["']([^"']+)["']`)

	// languageVersion = JavaLanguageVersion.of(21)
	gradleToolchain = regexp.MustCompile(`JavaLanguageVersion\.of\(\s*(\d+)\s*\)`)

	// sourceCompatibility = '17'   sourceCompatibility = JavaVersion.VERSION_17
	gradleCompatibility = regexp.MustCompile(`sourceCompatibility\s*=\s*(?:JavaVersion\.VERSION_)?["']?([0-9._]+)`)

	// rootProject.name = 'shop'
	gradleRootName = regexp.MustCompile(`rootProject\.name\s*=\s*["']([^"']+)["']`)

	// any quoted string, used for include 'a', 'b'
	quotedString = regexp.MustCompile(`["']([^"']+)["']`)
)

// gradleConfigurations are the dependency configurations we recognize.
var gradleConfigurations = map[string]bool{
	"implementation":      true,
	"api":                 true,
	"compileOnly":         true,
	"runtimeOnly":         true,
	"annotationProcessor": true,
	"developmentOnly":     true,
	"testImplementation":  true,
	"testCompileOnly":     true,
	"testRuntimeOnly":     true,
}

func isGradleProject(root string) bool {
	return gradleBuildFile(root) != "" ||
		fileExists(filepath.Join(root, "settings.gradle")) ||
		fileExists(filepath.Join(root, "settings.gradle.kts"))
}

// gradleBuildFile returns the name of the root build file, or "".
func gradleBuildFile(root string) string {
	for _, name := range []string{"build.gradle.kts", "build.gradle"} {
		if fileExists(filepath.Join(root, name)) {
			return name
		}
	}
	return ""
}

// readGradle fills project from the build and settings files in root.
func readGradle(project *Project, root string) error {
	if project.BuildFile != "" {
		data, err := os.ReadFile(filepath.Join(root, project.BuildFile))
		if err != nil {
			return err
		}
		readGradleBuild(project, string(data))
	}

	for _, name := range []string{"settings.gradle.kts", "settings.gradle"} {
		path := filepath.Join(root, name)
		if !fileExists(path) {
			continue
		}
		data, err := os.ReadFile(path)
		if err != nil {
			return err
		}
		readGradleSettings(project, string(data))
		break
	}
	return nil
}

func readGradleBuild(project *Project, text string) {
	for _, line := range strings.Split(text, "\n") {
		line = strings.TrimSpace(line)

		if m := gradleAssignment.FindStringSubmatch(line); m != nil {
			if m[1] == "group" {
				project.GroupID = m[2]
			} else {
				project.Version = m[2]
			}
			continue
		}

		if m := gradlePlugin.FindStringSubmatch(line); m != nil {
			project.Plugins = append(project.Plugins, Dependency{Artifact: m[1], Version: m[2]})
			continue
		}

		if m := gradleMavenBom.FindStringSubmatch(line); m != nil {
			bom := parseCoordinates(m[1])
			bom.Scope = "import"
			project.ManagedDependencies = append(project.ManagedDependencies, bom)
			continue
		}

		if m := gradleDependency.FindStringSubmatch(line); m != nil && gradleConfigurations[m[1]] {
			dependency := parseCoordinates(m[3])
			dependency.Scope = m[1]
			isPlatform := m[2] != ""
			if isPlatform {
				project.ManagedDependencies = append(project.ManagedDependencies, dependency)
			} else {
				project.Dependencies = append(project.Dependencies, dependency)
			}
		}
	}

	if m := gradleToolchain.FindStringSubmatch(text); m != nil {
		project.JavaVersion = m[1]
	} else if m := gradleCompatibility.FindStringSubmatch(text); m != nil {
		project.JavaVersion = strings.ReplaceAll(m[1], "_", ".") // VERSION_1_8 -> 1.8
	}
}

func readGradleSettings(project *Project, text string) {
	if m := gradleRootName.FindStringSubmatch(text); m != nil {
		project.ArtifactID = m[1]
	}

	for _, line := range strings.Split(text, "\n") {
		line = strings.TrimSpace(line)
		if !strings.HasPrefix(line, "include") {
			continue
		}
		// include ':app', ':lib:core'  ->  app, lib/core
		for _, m := range quotedString.FindAllStringSubmatch(line, -1) {
			path := strings.TrimPrefix(m[1], ":")
			project.Modules = append(project.Modules, strings.ReplaceAll(path, ":", "/"))
		}
	}
}

// parseCoordinates splits "group:artifact:version" (version optional).
func parseCoordinates(text string) Dependency {
	parts := strings.Split(text, ":")
	dependency := Dependency{Group: parts[0]}
	if len(parts) > 1 {
		dependency.Artifact = parts[1]
	}
	if len(parts) > 2 {
		dependency.Version = parts[2]
	}
	return dependency
}
