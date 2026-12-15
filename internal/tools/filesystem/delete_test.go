package filesystem

import (
	"os"
	"path/filepath"
	"strings"
	"testing"

	"multi_agent/internal/tools"
	"multi_agent/internal/tools/toolstest"
)

func TestDeleteFileDeletesAFile(t *testing.T) {
	workspace := toolstest.Workspace(t, map[string]string{
		"src/orders/OrderView.java": "package orders;\n\nrecord OrderView() {}\n",
	})
	changed := false
	catalog := tools.NewCatalog(DeleteFile{Workspace: workspace, AfterChange: func() { changed = true }})

	result := toolstest.Call(t, catalog, "delete_file", `{"path":"src/orders/OrderView.java"}`)
	if result.IsError || result.Content != "deleted src/orders/OrderView.java (3 lines)\n" {
		t.Fatalf("delete_file = %+v", result)
	}
	if _, err := os.Stat(filepath.Join(workspace.Root(), "src", "orders", "OrderView.java")); err == nil {
		t.Error("the file must be gone")
	}
	if !changed {
		t.Error("AfterChange should be called after a delete")
	}
	stats := catalog.Stats()
	if strings.Join(stats.FilesWritten, " ") != "src/orders/OrderView.java" || stats.LinesRemoved != 3 {
		t.Errorf("stats = %+v", stats)
	}
}

func TestDeleteFileRefuses(t *testing.T) {
	workspace := toolstest.Workspace(t, map[string]string{
		"src/A.java":     "class A {}\n",
		"src/sub/C.java": "class C {}\n",
	})
	catalog := tools.NewCatalog(DeleteFile{Workspace: workspace})
	cases := map[string]string{
		`{"path":"src/X.java"}`:  "does not exist",
		`{"path":"src/sub"}`:     "is a folder",
		`{"path":"../A.java"}`:   "outside the project",
		`{"path":".git/config"}`: "not part of the code",
		`{"path":""}`:            "give the path",
	}
	for args, want := range cases {
		result := toolstest.Call(t, catalog, "delete_file", args)
		if !result.IsError || !strings.Contains(result.Content, want) {
			t.Errorf("%s: got %+v, want an error with %q", args, result, want)
		}
	}
	if got := readTestFile(t, workspace, "src/sub/C.java"); got != "class C {}\n" {
		t.Errorf("a refused delete must leave the folder's files, got %q", got)
	}
}
