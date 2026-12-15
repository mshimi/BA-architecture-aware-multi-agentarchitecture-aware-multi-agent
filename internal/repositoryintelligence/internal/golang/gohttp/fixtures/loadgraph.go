package fixtures

import (
	"os"
	"path/filepath"
	"testing"

	"multi_agent/internal/repositoryintelligence/internal/golang/flow"
	"multi_agent/internal/repositoryintelligence/internal/golang/gomod"
	"multi_agent/internal/repositoryintelligence/internal/golang/loader"
)

// writeFiles creates files below root; the keys are relative paths.
func writeFiles(t *testing.T, root string, files map[string]string) {
	t.Helper()
	for name, content := range files {
		path := filepath.Join(root, filepath.FromSlash(name))
		if err := os.MkdirAll(filepath.Dir(path), 0o755); err != nil {
			t.Fatal(err)
		}
		if err := os.WriteFile(path, []byte(content), 0o644); err != nil {
			t.Fatal(err)
		}
	}
}

// LoadGraph writes a project and builds its call graph.
func LoadGraph(t *testing.T, files map[string]string) *flow.CallGraph {
	t.Helper()
	root := t.TempDir()
	writeFiles(t, root, files)
	project, err := gomod.Read(root)
	if err != nil {
		t.Fatal(err)
	}
	program, err := loader.Load(project)
	if err != nil {
		t.Fatal(err)
	}
	return flow.New(program)
}
