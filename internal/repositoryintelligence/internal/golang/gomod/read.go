package gomod

import (
	"path/filepath"
	"sort"
)

// Read reads go.work or go.mod and lists the Go files of the project.
func Read(root string) (Project, error) {
	project := Project{Root: root}

	switch {
	case fileExists(filepath.Join(root, "go.work")):
		project.BuildFile = "go.work"
		dirs, err := readWorkspace(filepath.Join(root, "go.work"))
		if err != nil {
			return Project{}, err
		}
		for _, dir := range dirs {
			mod, err := readModFile(root, dir)
			if err != nil {
				return Project{}, err
			}
			project.Mods = append(project.Mods, mod)
		}

	case fileExists(filepath.Join(root, "go.mod")):
		project.BuildFile = "go.mod"
		mod, err := readModFile(root, ".")
		if err != nil {
			return Project{}, err
		}
		project.Mods = []Mod{mod}

	default:
		return Project{}, ErrNoGoProject
	}

	for _, mod := range project.Mods {
		sources, tests, err := listGoFiles(root, mod.Dir)
		if err != nil {
			return Project{}, err
		}
		project.SourceFiles = append(project.SourceFiles, sources...)
		project.TestFiles = append(project.TestFiles, tests...)
	}
	sort.Strings(project.SourceFiles)
	sort.Strings(project.TestFiles)
	return project, nil
}
