package evaluation

import (
	"path/filepath"
	"strings"
)

// plannedPaths is the set of the planned files in git's form: "/"
// separators, no leading "./".
func plannedPaths(planned []string) map[string]bool {
	set := map[string]bool{}
	for _, path := range planned {
		set[strings.TrimPrefix(filepath.ToSlash(strings.TrimSpace(path)), "./")] = true
	}
	return set
}

// notIn returns the files that are not in the set.
func notIn(files []string, set map[string]bool) []string {
	var list []string
	for _, file := range files {
		if !set[file] {
			list = append(list, file)
		}
	}
	return list
}
