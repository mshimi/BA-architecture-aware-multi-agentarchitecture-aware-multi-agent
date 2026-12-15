package filesystem

import (
	"os"
	"path/filepath"
	"strings"
	"testing"

	"multi_agent/internal/tools"
	"multi_agent/internal/tools/toolstest"
)

func readTestFile(t *testing.T, workspace *tools.Workspace, path string) string {
	t.Helper()
	content, err := os.ReadFile(filepath.Join(workspace.Root(), filepath.FromSlash(path)))
	if err != nil {
		t.Fatal(err)
	}
	return string(content)
}

func TestApplyPatchReplacesText(t *testing.T) {
	workspace := toolstest.Workspace(t, map[string]string{
		"src/Order.java": "class Order {\n    int total() {\n        return 0;\n    }\n}\n",
	})
	changed := false
	catalog := tools.NewCatalog(ApplyPatch{Workspace: workspace, AfterChange: func() { changed = true }})

	result := toolstest.Call(t, catalog, "apply_patch", `{"edits":[
		{"path":"src/Order.java","old_text":"        return 0;\n","new_text":"        int sum = 0;\n        return sum;\n"},
		{"path":"src/Order.java","old_text":"class Order {","new_text":"public class Order {"}]}`)
	if result.IsError || result.Content != "changed src/Order.java: +3 -2 lines\n" {
		t.Fatalf("apply_patch = %+v", result)
	}
	want := "public class Order {\n    int total() {\n        int sum = 0;\n        return sum;\n    }\n}\n"
	if got := readTestFile(t, workspace, "src/Order.java"); got != want {
		t.Errorf("file =\n%s\nwant\n%s", got, want)
	}
	if !changed {
		t.Error("AfterChange should be called after a write")
	}
	stats := catalog.Stats()
	if strings.Join(stats.FilesWritten, " ") != "src/Order.java" || stats.LinesAdded != 3 || stats.LinesRemoved != 2 {
		t.Errorf("stats = %+v", stats)
	}
}

func TestApplyPatchCreatesFiles(t *testing.T) {
	workspace := toolstest.Workspace(t, map[string]string{"README.md": "x"})
	catalog := tools.NewCatalog(ApplyPatch{Workspace: workspace})

	result := toolstest.Call(t, catalog, "apply_patch", `{"edits":[{"path":"src/shop/Cart.java","old_text":"","new_text":"class Cart {}\n"}]}`)
	if result.IsError || result.Content != "created src/shop/Cart.java: +1 -0 lines\n" {
		t.Fatalf("create = %+v", result)
	}
	if got := readTestFile(t, workspace, "src/shop/Cart.java"); got != "class Cart {}\n" {
		t.Errorf("new file = %q", got)
	}
	again := toolstest.Call(t, catalog, "apply_patch", `{"edits":[{"path":"src/shop/Cart.java","old_text":"","new_text":"x"}]}`)
	if !again.IsError || !strings.Contains(again.Content, "already exists") {
		t.Errorf("creating an existing file = %+v", again)
	}
}

func TestApplyPatchKeepsWindowsLineEndings(t *testing.T) {
	workspace := toolstest.Workspace(t, map[string]string{"A.java": "class A {\r\n    void a() {}\r\n}\r\n"})
	catalog := tools.NewCatalog(ApplyPatch{Workspace: workspace})

	result := toolstest.Call(t, catalog, "apply_patch", `{"edits":[{"path":"A.java","old_text":"    void a() {}\n","new_text":"    void a() {}\n    void b() {}\n"}]}`)
	if result.IsError {
		t.Fatalf("apply_patch = %+v", result)
	}
	if got := readTestFile(t, workspace, "A.java"); got != "class A {\r\n    void a() {}\r\n    void b() {}\r\n}\r\n" {
		t.Errorf("file = %q", got)
	}
}

func TestApplyPatchAllOrNothing(t *testing.T) {
	original := "class A {\n    int x = 1;\n    int y = 1;\n}\n"
	workspace := toolstest.Workspace(t, map[string]string{"A.java": original, "B.java": "class B {}\n"})
	catalog := tools.NewCatalog(ApplyPatch{Workspace: workspace})

	cases := map[string]string{
		// The first edit fits, the second does not: nothing is written.
		`{"edits":[{"path":"B.java","old_text":"class B","new_text":"class C"},{"path":"A.java","old_text":"int z","new_text":"int w"}]}`: "edit 2 (A.java): old_text is not in the file",
		`{"edits":[{"path":"A.java","old_text":" = 1;","new_text":" = 2;"}]}`:                                                             "is in the file 2 times",
		`{"edits":[{"path":"Missing.java","old_text":"a","new_text":"b"}]}`:                                                               "does not exist; give an empty old_text",
		`{"edits":[{"path":"../Outside.java","old_text":"","new_text":"x"}]}`:                                                             "outside the project",
		`{"edits":[{"path":"target/X.java","old_text":"","new_text":"x"}]}`:                                                               "not part of the code",
		`{"edits":[]}`: "at least one edit",
	}
	for args, want := range cases {
		result := toolstest.Call(t, catalog, "apply_patch", args)
		if !result.IsError || !strings.Contains(result.Content, want) {
			t.Errorf("apply_patch %s = %+v, want an error with %q", args, result, want)
		}
	}
	if got := readTestFile(t, workspace, "A.java"); got != original {
		t.Errorf("A.java changed after failed patches: %q", got)
	}
	if got := readTestFile(t, workspace, "B.java"); got != "class B {}\n" {
		t.Errorf("B.java was written although edit 2 failed: %q", got)
	}
	if stats := catalog.Stats(); len(stats.FilesWritten) != 0 {
		t.Errorf("failed patches must not count as writes: %+v", stats.FilesWritten)
	}
}

func TestChangedLinesLeaveOutContext(t *testing.T) {
	// The model gives context lines around the change; like git, they
	// are not counted.
	oldText := "    return x;\n}\n\nvoid next() {"
	newText := "    audit(x);\n    return x;\n}\n\nvoid audit(int x) {}\n\nvoid next() {"
	if added, removed := changedLines(oldText, newText); added != 3 || removed != 0 {
		t.Errorf("changedLines = +%d -%d, want +3 -0", added, removed)
	}
	if added, removed := changedLines("int a;\nint b;", "int a;\nlong b;"); added != 1 || removed != 1 {
		t.Errorf("one changed line = +%d -%d, want +1 -1", added, removed)
	}
}
