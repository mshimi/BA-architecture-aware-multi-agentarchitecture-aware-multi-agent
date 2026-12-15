package testsupport

import (
	"fmt"
	"os"
	"path/filepath"
)

// bundledSample finds a snapshot in the current Go module. These fixtures
// are versioned with the tests, rather than being separate Git checkouts.
// Their contents are checked by the sample and regression expectations.
func bundledSample(sample Sample) (string, error) {
	dir, err := os.Getwd()
	if err != nil {
		return "", err
	}
	for {
		if _, err := os.Stat(filepath.Join(dir, "go.mod")); err == nil {
			path := filepath.Join(dir, "test-projects", sample.Name)
			info, err := os.Stat(path)
			if os.IsNotExist(err) {
				return "", nil
			}
			if err != nil {
				return "", err
			}
			if !info.IsDir() {
				return "", fmt.Errorf("%s is not a directory", path)
			}
			marker := "go.mod"
			if sample.Language == "java" {
				marker = "pom.xml"
			}
			info, err = os.Stat(filepath.Join(path, marker))
			if err != nil {
				return "", fmt.Errorf("incomplete bundled sample %s: %w", sample.Name, err)
			}
			if info.IsDir() {
				return "", fmt.Errorf("bundled sample %s: %s is not a file", sample.Name, marker)
			}
			return path, nil
		} else if !os.IsNotExist(err) {
			return "", err
		}
		parent := filepath.Dir(dir)
		if parent == dir {
			return "", nil
		}
		dir = parent
	}
}
