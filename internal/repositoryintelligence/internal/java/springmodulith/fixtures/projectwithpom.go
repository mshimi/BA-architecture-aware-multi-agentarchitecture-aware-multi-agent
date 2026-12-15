package fixtures

import (
	"os"
	"path/filepath"
	"testing"
)

// ProjectWithPom creates a temporary project directory containing pom.xml.
func ProjectWithPom(t *testing.T, pom string) string {
	t.Helper()
	dir := t.TempDir()
	if err := os.WriteFile(filepath.Join(dir, "pom.xml"), []byte(pom), 0o644); err != nil {
		t.Fatal(err)
	}
	return dir
}
