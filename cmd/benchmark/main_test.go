package main

import (
	"context"
	"os"
	"os/exec"
	"path/filepath"
	"testing"

	"multi_agent/internal/benchmark"
)

// TestPrepareOriginal: the guard tests run on the prepared task, except
// when its setup breaks the build; then they run on the project without
// the setup.
func TestPrepareOriginal(t *testing.T) {
	if _, err := exec.LookPath("git"); err != nil {
		t.Skip("git is not installed")
	}
	git := func(dir string, args ...string) string {
		command := exec.Command("git", args...)
		command.Dir = dir
		command.Env = append(os.Environ(), "GIT_AUTHOR_NAME=t", "GIT_AUTHOR_EMAIL=t@t", "GIT_COMMITTER_NAME=t", "GIT_COMMITTER_EMAIL=t@t")
		output, err := command.CombinedOutput()
		if err != nil {
			t.Fatalf("git %v: %v\n%s", args, err, output)
		}
		return string(output)
	}
	source := t.TempDir()
	git(source, "init", "-q")
	os.WriteFile(filepath.Join(source, "Media.java"), []byte("class Media {}\n"), 0o644)
	git(source, "add", ".")
	git(source, "commit", "-q", "-m", "first")
	commit := git(source, "rev-parse", "HEAD")[:40]

	folder := t.TempDir()
	os.WriteFile(filepath.Join(folder, "setup.patch"), []byte(`diff --git a/Media.java b/Media.java
--- a/Media.java
+++ b/Media.java
@@ -1 +1 @@
-class Media {}
+class Media { half done
`), 0o644)
	project := benchmark.Project{Commit: commit}
	tests := []struct {
		breaks bool
		want   string
	}{
		{false, "class Media { half done\n"},
		{true, "class Media {}\n"},
	}
	for _, test := range tests {
		task := benchmark.Task{ID: "N9", SetupPatch: "setup.patch", SetupBreaksBuild: test.breaks, Folder: folder}
		dest := filepath.Join(t.TempDir(), "project")
		if err := prepareOriginal(context.Background(), project, task, source, dest); err != nil {
			t.Fatal(err)
		}
		content, _ := os.ReadFile(filepath.Join(dest, "Media.java"))
		if string(content) != test.want {
			t.Errorf("setup breaks the build %v: %q, want %q", test.breaks, content, test.want)
		}
	}
}
