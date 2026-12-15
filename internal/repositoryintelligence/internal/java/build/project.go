package build

import (
	"io/fs"
	"os"
	"path/filepath"
	"strings"
)

// Project is the general information about a Java project, read from its
// build files and its directory layout. It knows nothing about frameworks.
type Project struct {
	Root       string // absolute or as given by the caller
	BuildTool  string // "maven", "gradle", or "" if no build file was found
	BuildFile  string // e.g. "pom.xml", relative to Root
	HasWrapper bool   // mvnw or gradlew is present

	GroupID     string
	ArtifactID  string
	Version     string
	JavaVersion string // e.g. "21"; empty if not declared

	Parent              Dependency   // Maven parent; empty Artifact if none
	Dependencies        []Dependency // declared dependencies
	ManagedDependencies []Dependency // dependency management and BOMs
	Plugins             []Dependency // build plugins
	Modules             []string     // sub-projects, as directories relative to Root

	SourceRoots []string // e.g. "src/main/java", relative to Root, with forward slashes
	TestRoots   []string // e.g. "src/test/java"
	SourceFiles int      // number of .java files in the source roots
	TestFiles   int      // number of .java files in the test roots
}

// Dependency is a library or plugin, identified Maven-style.
type Dependency struct {
	Group    string
	Artifact string
	Version  string // as declared; empty if managed elsewhere
	Scope    string // Maven scope ("compile", "test", "import") or Gradle configuration ("implementation", ...)
}

// ReadProject reads the build files and the directory layout of the
// project at root.
func ReadProject(root string) (Project, error) {
	project := Project{Root: root}

	switch {
	case fileExists(filepath.Join(root, "pom.xml")):
		project.BuildTool = "maven"
		project.BuildFile = "pom.xml"
		project.HasWrapper = fileExists(filepath.Join(root, "mvnw"))
		if err := readMaven(&project, filepath.Join(root, "pom.xml")); err != nil {
			return Project{}, err
		}

	case isGradleProject(root):
		project.BuildTool = "gradle"
		project.BuildFile = gradleBuildFile(root)
		project.HasWrapper = fileExists(filepath.Join(root, "gradlew"))
		if err := readGradle(&project, root); err != nil {
			return Project{}, err
		}
	}

	if project.ArtifactID == "" {
		project.ArtifactID = filepath.Base(root)
	}

	project.SourceRoots = findRoots(root, project.Modules, "src/main/java")
	project.TestRoots = findRoots(root, project.Modules, "src/test/java")
	project.SourceFiles = countJavaFiles(root, project.SourceRoots)
	project.TestFiles = countJavaFiles(root, project.TestRoots)

	return project, nil
}

// findRoots returns the given standard directory (e.g. "src/main/java")
// for the root project and every module, where it exists.
func findRoots(root string, modules []string, standard string) []string {
	directories := append([]string{""}, modules...)

	var roots []string
	for _, dir := range directories {
		candidate := filepath.ToSlash(filepath.Join(dir, standard))
		if dirExists(filepath.Join(root, candidate)) {
			roots = append(roots, candidate)
		}
	}
	return roots
}

// countJavaFiles counts the .java files below the given roots.
func countJavaFiles(root string, roots []string) int {
	count := 0
	for _, r := range roots {
		filepath.WalkDir(filepath.Join(root, r), func(path string, d fs.DirEntry, err error) error {
			if err == nil && !d.IsDir() && strings.HasSuffix(path, ".java") {
				count++
			}
			return nil
		})
	}
	return count
}

func fileExists(path string) bool {
	info, err := os.Stat(path)
	return err == nil && !info.IsDir()
}

func dirExists(path string) bool {
	info, err := os.Stat(path)
	return err == nil && info.IsDir()
}
