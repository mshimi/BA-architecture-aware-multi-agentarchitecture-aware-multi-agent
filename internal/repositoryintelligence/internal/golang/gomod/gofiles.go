package gomod

import (
	"io/fs"
	"os"
	"path/filepath"
	"strings"
)

// listGoFiles lists the .go files of one module, the way the go command
// sees them: folders named vendor or testdata, and folders starting with
// "." or "_", are skipped, and so are folders with their own go.mod (another
// module).
func listGoFiles(root, dir string) (sources, tests []string, err error) {
	start := filepath.Join(root, dir)
	err = filepath.WalkDir(start, func(path string, d fs.DirEntry, err error) error {
		if err != nil {
			return err
		}
		name := d.Name()
		if d.IsDir() {
			if path == start {
				return nil
			}
			if name == "vendor" || name == "testdata" || strings.HasPrefix(name, ".") || strings.HasPrefix(name, "_") {
				return filepath.SkipDir
			}
			if fileExists(filepath.Join(path, "go.mod")) {
				return filepath.SkipDir
			}
			return nil
		}
		if !strings.HasSuffix(name, ".go") || strings.HasPrefix(name, ".") || strings.HasPrefix(name, "_") {
			return nil
		}

		relative, err := filepath.Rel(root, path)
		if err != nil {
			return err
		}
		relative = filepath.ToSlash(relative)
		if strings.HasSuffix(name, "_test.go") {
			tests = append(tests, relative)
		} else {
			sources = append(sources, relative)
		}
		return nil
	})
	return sources, tests, err
}

func fileExists(path string) bool {
	info, err := os.Stat(path)
	return err == nil && !info.IsDir()
}
