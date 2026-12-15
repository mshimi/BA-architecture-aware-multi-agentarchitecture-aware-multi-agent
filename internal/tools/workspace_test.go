package tools

import (
	"os"
	"path/filepath"
	"strings"
	"testing"
)

// newTestWorkspace writes files into a temporary project folder.
func newTestWorkspace(t *testing.T, files map[string]string) *Workspace {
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
	workspace, err := NewWorkspace(root)
	if err != nil {
		t.Fatal(err)
	}
	return workspace
}

func TestWorkspaceResolve(t *testing.T) {
	workspace := newTestWorkspace(t, map[string]string{"src/A.java": "class A {}"})

	if path, message := workspace.Resolve("src/A.java"); message != "" || workspace.Relative(path) != "src/A.java" {
		t.Errorf("Resolve(src/A.java) = %q, %q", path, message)
	}
	if path, message := workspace.Resolve(""); message != "" || path != workspace.Root() {
		t.Errorf("Resolve(\"\") = %q, %q; want the root", path, message)
	}

	refused := map[string]string{
		"../secret.txt":        "outside the project",
		"src/../../secret.txt": "outside the project",
		"target/classes":       "not part of the code",
		".git/config":          "not part of the code",
	}
	if filepath.Separator == '\\' {
		refused[`C:\Windows\win.ini`] = "absolute"
	} else {
		refused["/etc/passwd"] = "absolute"
	}
	for path, want := range refused {
		if _, message := workspace.Resolve(path); !strings.Contains(message, want) {
			t.Errorf("Resolve(%q) message = %q, want it to say %q", path, message, want)
		}
	}
}

func TestWorkspaceRefusesSymlinksOut(t *testing.T) {
	outside := t.TempDir()
	os.WriteFile(filepath.Join(outside, "secret.txt"), []byte("secret"), 0o644)
	workspace := newTestWorkspace(t, map[string]string{"README.md": "x"})
	if err := os.Symlink(outside, filepath.Join(workspace.Root(), "link")); err != nil {
		t.Skip("symlinks are not allowed here:", err)
	}
	if _, message := workspace.Resolve("link/secret.txt"); !strings.Contains(message, "outside the project") {
		t.Errorf("a symlink out of the project should be refused, message = %q", message)
	}
}

func TestIsBinary(t *testing.T) {
	if IsBinary([]byte("class A {}\n")) {
		t.Error("text is not binary")
	}
	if !IsBinary([]byte{0xCA, 0xFE, 0xBA, 0xBE, 0x00, 0x00}) {
		t.Error("a class file is binary")
	}
}
