// Package toolstest helps the tests of the tool packages: a project folder
// with files, and calls through a catalog as an agent makes them.
package toolstest

import (
	"context"
	"encoding/json"
	"os"
	"path/filepath"
	"testing"

	"multi_agent/internal/tools"
)

// Workspace writes files into a temporary project folder.
func Workspace(t *testing.T, files map[string]string) *tools.Workspace {
	t.Helper()
	root := t.TempDir()
	for path, content := range files {
		full := filepath.Join(root, filepath.FromSlash(path))
		if err := os.MkdirAll(filepath.Dir(full), 0o755); err != nil {
			t.Fatal(err)
		}
		if err := os.WriteFile(full, []byte(content), 0o644); err != nil {
			t.Fatal(err)
		}
	}
	workspace, err := tools.NewWorkspace(root)
	if err != nil {
		t.Fatal(err)
	}
	return workspace
}

// Call runs a tool through a catalog, as an agent would.
func Call(t *testing.T, catalog *tools.Catalog, name, args string) tools.Result {
	t.Helper()
	return catalog.Call(context.Background(), name, json.RawMessage(args))
}
