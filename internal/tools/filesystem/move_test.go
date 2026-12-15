package filesystem

import (
	"os"
	"path/filepath"
	"strings"
	"testing"

	"multi_agent/internal/tools"
	"multi_agent/internal/tools/toolstest"
)

func TestMoveFileMovesAClassIntoAnotherPackage(t *testing.T) {
	workspace := toolstest.Workspace(t, map[string]string{
		"src/catalog/ProductApi.java": "package catalog;\n\npublic class ProductApi {}\n",
	})
	changed := false
	catalog := tools.NewCatalog(MoveFile{Workspace: workspace, AfterChange: func() { changed = true }})

	result := toolstest.Call(t, catalog, "move_file", `{"from":"src/catalog/ProductApi.java","to":"src/catalog/api/ProductApi.java"}`)
	if result.IsError || result.Content != "moved src/catalog/ProductApi.java to src/catalog/api/ProductApi.java (3 lines)\n" {
		t.Fatalf("move_file = %+v", result)
	}
	if got := readTestFile(t, workspace, "src/catalog/api/ProductApi.java"); got != "package catalog;\n\npublic class ProductApi {}\n" {
		t.Errorf("the content must stay as it is, got %q", got)
	}
	if _, err := os.Stat(filepath.Join(workspace.Root(), "src", "catalog", "ProductApi.java")); err == nil {
		t.Error("the old file must be gone")
	}
	if !changed {
		t.Error("AfterChange should be called after a move")
	}
	stats := catalog.Stats()
	if strings.Join(stats.FilesWritten, " ") != "src/catalog/ProductApi.java src/catalog/api/ProductApi.java" ||
		stats.LinesAdded != 3 || stats.LinesRemoved != 3 {
		t.Errorf("stats = %+v", stats)
	}
}

func TestMoveFileRefuses(t *testing.T) {
	workspace := toolstest.Workspace(t, map[string]string{
		"src/A.java":     "class A {}\n",
		"src/B.java":     "class B {}\n",
		"src/sub/C.java": "class C {}\n",
	})
	catalog := tools.NewCatalog(MoveFile{Workspace: workspace})
	cases := map[string]string{
		`{"from":"src/A.java","to":"src/B.java"}`:    "exists already",
		`{"from":"src/X.java","to":"src/Y.java"}`:    "does not exist",
		`{"from":"src/sub","to":"src/other"}`:        "is a folder",
		`{"from":"src/A.java","to":"../A.java"}`:     "outside the project",
		`{"from":"src/A.java","to":".git/A.java"}`:   "not part of the code",
		`{"from":"src/A.java","to":"target/A.java"}`: "not part of the code",
		`{"from":"src/A.java","to":""}`:              "give both from and to",
		`{"from":"C:/Windows/A.java","to":"A.java"}`: "absolute",
	}
	for args, want := range cases {
		result := toolstest.Call(t, catalog, "move_file", args)
		if !result.IsError || !strings.Contains(result.Content, want) {
			t.Errorf("%s: got %+v, want an error with %q", args, result, want)
		}
	}
	if got := readTestFile(t, workspace, "src/A.java"); got != "class A {}\n" {
		t.Errorf("a refused move must leave the file, got %q", got)
	}
}
