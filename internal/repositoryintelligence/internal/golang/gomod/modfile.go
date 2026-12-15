package gomod

import (
	"os"
	"path/filepath"
	"strings"
)

// readModFile parses the go.mod in a folder. Only the lines we need are
// read: module, go and require (single lines and blocks).
func readModFile(root, dir string) (Mod, error) {
	data, err := os.ReadFile(filepath.Join(root, dir, "go.mod"))
	if err != nil {
		return Mod{}, err
	}
	mod := Mod{Dir: filepath.ToSlash(dir)}

	inRequireBlock := false
	for _, line := range strings.Split(string(data), "\n") {
		line, comment, _ := strings.Cut(line, "//")
		fields := strings.Fields(line)
		if len(fields) == 0 {
			continue
		}

		switch {
		case inRequireBlock && fields[0] == ")":
			inRequireBlock = false
		case inRequireBlock && len(fields) >= 2:
			mod.Requires = append(mod.Requires, newRequire(fields[0], fields[1], comment))
		case fields[0] == "module" && len(fields) >= 2:
			mod.Path = strings.Trim(fields[1], `"`)
		case fields[0] == "go" && len(fields) >= 2:
			mod.GoVersion = fields[1]
		case fields[0] == "require" && len(fields) >= 2 && fields[1] == "(":
			inRequireBlock = true
		case fields[0] == "require" && len(fields) >= 3:
			mod.Requires = append(mod.Requires, newRequire(fields[1], fields[2], comment))
		}
	}
	return mod, nil
}

func newRequire(path, version, comment string) Require {
	return Require{
		Path:     strings.Trim(path, `"`),
		Version:  version,
		Indirect: strings.TrimSpace(comment) == "indirect",
	}
}
