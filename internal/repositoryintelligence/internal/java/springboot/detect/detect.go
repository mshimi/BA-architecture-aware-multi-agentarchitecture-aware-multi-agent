package detect

import (
	"fmt"
	"io/fs"
	"os"
	"path/filepath"
	"strings"

	"multi_agent/internal/repositoryintelligence/internal/java/build"
	"multi_agent/internal/repositoryintelligence/internal/java/parser"
	"multi_agent/internal/repositoryintelligence/internal/java/syntax"
)

// Detect reads the build files and finds the application class.
func Detect(projectPath string) (Application, error) {
	javaProject, err := build.ReadProject(projectPath)
	if err != nil {
		return Application{}, err
	}

	application, file, err := findApplicationClass(projectPath, javaProject.SourceRoots)
	if err != nil {
		return Application{}, err
	}

	return Application{
		Java:              javaProject,
		ApplicationClass:  application.QualifiedName,
		ApplicationFile:   file,
		BasePackage:       packageOf(application),
		SpringBootVersion: springBootVersion(javaProject),
	}, nil
}

// applicationClass is one @SpringBootApplication class and its file.
type applicationClass struct {
	typ  syntax.Type
	file string // relative to the project root, with forward slashes
}

// findApplicationClass searches the main source roots for the one top-level
// class annotated with @SpringBootApplication. Test roots are not searched,
// because tests often declare their own application classes.
func findApplicationClass(projectPath string, sourceRoots []string) (syntax.Type, string, error) {
	var found []applicationClass

	for _, root := range sourceRoots {
		err := filepath.WalkDir(filepath.Join(projectPath, root), func(path string, d fs.DirEntry, err error) error {
			if err != nil {
				return err
			}
			if d.IsDir() || !strings.HasSuffix(path, ".java") {
				return nil
			}

			data, err := os.ReadFile(path)
			if err != nil {
				return err
			}
			// Cheap text check first, so only a few files are parsed.
			if !strings.Contains(string(data), "SpringBootApplication") {
				return nil
			}

			file := parser.Parse(path, string(data))
			for _, typ := range file.Types {
				if typ.Outer == "" && isApplicationAnnotated(typ) {
					relative, _ := filepath.Rel(projectPath, path)
					found = append(found, applicationClass{typ: typ, file: filepath.ToSlash(relative)})
				}
			}
			return nil
		})
		if err != nil {
			return syntax.Type{}, "", err
		}
	}

	if len(found) == 0 {
		return syntax.Type{}, "", ErrNoApplicationClass
	}
	if len(found) > 1 {
		var names []string
		for _, f := range found {
			names = append(names, f.typ.QualifiedName)
		}
		return syntax.Type{}, "", fmt.Errorf("%w: %s", ErrSeveralApplicationClasses, strings.Join(names, ", "))
	}
	return found[0].typ, found[0].file, nil
}

// isApplicationAnnotated is true for @SpringBootApplication, written with or
// without its package.
func isApplicationAnnotated(typ syntax.Type) bool {
	_, found := syntax.FindAnnotation(typ.Annotations, "SpringBootApplication")
	return found
}

// packageOf returns the package of a top-level type:
// "com.example.demo.DemoApplication" -> "com.example.demo".
func packageOf(typ syntax.Type) string {
	return strings.TrimSuffix(strings.TrimSuffix(typ.QualifiedName, typ.Name), ".")
}

// springBootVersion looks in the parent, the plugins and the managed
// dependencies of the build file.
func springBootVersion(project build.Project) string {
	if project.Parent.Artifact == "spring-boot-starter-parent" {
		return project.Parent.Version
	}
	for _, plugin := range project.Plugins {
		if plugin.Artifact == "spring-boot-maven-plugin" || plugin.Artifact == "org.springframework.boot" {
			if plugin.Version != "" {
				return plugin.Version
			}
		}
	}
	for _, managed := range project.ManagedDependencies {
		if managed.Artifact == "spring-boot-dependencies" {
			return managed.Version
		}
	}
	return ""
}
