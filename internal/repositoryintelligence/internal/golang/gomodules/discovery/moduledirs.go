package discovery

import (
	"path"
	"sort"
	"strings"

	"multi_agent/internal/repositoryintelligence/internal/golang/gomod"
)

// ModuleDirs returns the module folders of a project, sorted:
//
//   - folders that have their own internal/ folder with Go code. The root
//     of a Go module is not one: its internal/ folder is shared by the
//     whole project.
//   - in a go.work workspace, every Go module but the one at the root:
//     each has its own go.mod, a boundary even stronger than internal/.
func ModuleDirs(project gomod.Project) []string {
	roots := map[string]bool{}
	for _, mod := range project.Mods {
		roots[mod.Dir] = true
	}
	found := map[string]bool{}
	if project.BuildFile == "go.work" {
		for _, mod := range project.Mods {
			if mod.Dir != "." && hasGoFiles(project, mod.Dir) {
				found[mod.Dir] = true
			}
		}
	}
	for _, file := range project.SourceFiles {
		dir := path.Dir(file)
		parts := strings.Split(dir, "/")
		for i, part := range parts {
			if part != "internal" || i == 0 {
				continue
			}
			owner := strings.Join(parts[:i], "/")
			if !roots[owner] {
				found[owner] = true
			}
		}
	}
	var dirs []string
	for dir := range found {
		dirs = append(dirs, dir)
	}
	sort.Strings(dirs)
	return dirs
}

// hasGoFiles is true when a folder or one below it holds production Go files.
func hasGoFiles(project gomod.Project, dir string) bool {
	for _, file := range project.SourceFiles {
		if strings.HasPrefix(file, dir+"/") {
			return true
		}
	}
	return false
}
