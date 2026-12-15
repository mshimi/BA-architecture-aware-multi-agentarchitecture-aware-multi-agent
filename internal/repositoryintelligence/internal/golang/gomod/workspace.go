package gomod

import (
	"os"
	"path/filepath"
	"strings"
)

// readWorkspace returns the folders listed by "use" in a go.work file.
func readWorkspace(file string) ([]string, error) {
	data, err := os.ReadFile(file)
	if err != nil {
		return nil, err
	}
	var dirs []string
	inUseBlock := false
	for _, line := range strings.Split(string(data), "\n") {
		line, _, _ = strings.Cut(line, "//")
		fields := strings.Fields(line)
		if len(fields) == 0 {
			continue
		}
		switch {
		case inUseBlock && fields[0] == ")":
			inUseBlock = false
		case inUseBlock:
			dirs = append(dirs, cleanDir(fields[0]))
		case fields[0] == "use" && len(fields) >= 2 && fields[1] == "(":
			inUseBlock = true
		case fields[0] == "use" && len(fields) >= 2:
			dirs = append(dirs, cleanDir(fields[1]))
		}
	}
	return dirs, nil
}

func cleanDir(dir string) string {
	return filepath.ToSlash(filepath.Clean(strings.Trim(dir, `"`)))
}
