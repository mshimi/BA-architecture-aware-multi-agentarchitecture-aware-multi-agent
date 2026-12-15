package sources

import (
	"io/fs"
	"path/filepath"
	"strings"

	"multi_agent/internal/repositoryintelligence/internal/java/build"
	"multi_agent/internal/repositoryintelligence/internal/java/parser"
	"multi_agent/internal/repositoryintelligence/internal/java/syntax"
)

// Read parses every .java file in the project's main source roots.
// File paths in the result are relative to the project root, with forward
// slashes.
func Read(project build.Project) ([]syntax.File, error) {
	return readRoots(project, project.SourceRoots)
}

// readRoots parses every .java file below the given roots.
func readRoots(project build.Project, roots []string) ([]syntax.File, error) {
	var files []syntax.File

	for _, root := range roots {
		err := filepath.WalkDir(filepath.Join(project.Root, root), func(path string, d fs.DirEntry, err error) error {
			if err != nil {
				return err
			}
			if d.IsDir() || !strings.HasSuffix(path, ".java") {
				return nil
			}

			file, err := parser.ReadFile(path)
			if err != nil {
				return err
			}
			relative, err := filepath.Rel(project.Root, path)
			if err != nil {
				return err
			}
			file.Path = filepath.ToSlash(relative)
			files = append(files, file)
			return nil
		})
		if err != nil {
			return nil, err
		}
	}
	return files, nil
}
