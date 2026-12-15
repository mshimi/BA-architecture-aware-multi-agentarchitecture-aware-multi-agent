package git

import (
	"os"
	"os/exec"
	"path/filepath"
	"strings"
	"testing"

	"multi_agent/internal/tools"
	"multi_agent/internal/tools/toolstest"
)

// newGitWorkspace makes a git repository with one commit. The project is
// the folder "demo" inside it, as with a project in a monorepo.
func newGitWorkspace(t *testing.T) *tools.Workspace {
	t.Helper()
	if _, err := exec.LookPath("git"); err != nil {
		t.Skip("git is not installed")
	}
	repository := t.TempDir()
	run := func(args ...string) {
		t.Helper()
		command := exec.Command("git", args...)
		command.Dir = repository
		if output, err := command.CombinedOutput(); err != nil {
			t.Fatalf("git %v: %v\n%s", args, err, output)
		}
	}
	write := func(path, content string) {
		full := filepath.Join(repository, filepath.FromSlash(path))
		os.MkdirAll(filepath.Dir(full), 0o755)
		os.WriteFile(full, []byte(content), 0o644)
	}
	run("init", "-q", "-b", "main")
	run("config", "user.email", "test@example.com")
	run("config", "user.name", "Test")
	run("config", "core.autocrlf", "false")
	write("demo/src/Order.java", "class Order {\n    int total;\n}\n")
	write("other/Readme.md", "not the project\n")
	run("add", ".")
	run("commit", "-q", "-m", "first")

	write("demo/src/Order.java", "class Order {\n    long total;\n}\n") // changed
	write("demo/src/Cart.java", "class Cart {}\n")                      // new
	write("other/Readme.md", "changed, but outside the project\n")

	workspace, err := tools.NewWorkspace(filepath.Join(repository, "demo"))
	if err != nil {
		t.Fatal(err)
	}
	return workspace
}

func TestGitStatus(t *testing.T) {
	catalog := tools.NewCatalog(Status{newGitWorkspace(t)})
	result := toolstest.Call(t, catalog, "git_status", `{}`)
	want := "branch main\n2 changed files\n M src/Order.java\n?? src/Cart.java\n"
	if result.IsError || result.Content != want {
		t.Errorf("git_status = %+v\nwant %q (paths from the project folder, other/ left out)", result, want)
	}
}

func TestGitDiff(t *testing.T) {
	catalog := tools.NewCatalog(Diff{newGitWorkspace(t)})

	diff := toolstest.Call(t, catalog, "git_diff", `{}`)
	if diff.IsError || !strings.Contains(diff.Content, "--- a/src/Order.java") || !strings.Contains(diff.Content, "-    int total;\n+    long total;") {
		t.Errorf("git_diff = %+v", diff)
	}
	if strings.Contains(diff.Content, "Readme") {
		t.Error("the diff must stay inside the project folder")
	}
	stat := toolstest.Call(t, catalog, "git_diff", `{"stat_only":true}`)
	if !strings.Contains(stat.Content, "src/Order.java | 2 +-") {
		t.Errorf("stat = %q", stat.Content)
	}
	staged := toolstest.Call(t, catalog, "git_diff", `{"staged":true}`)
	if staged.Content != "no changes\n" {
		t.Errorf("staged = %q", staged.Content)
	}
	if result := toolstest.Call(t, catalog, "git_diff", `{"path":"src/Cart.java"}`); !strings.Contains(result.Content, "listed by git_status") {
		t.Errorf("a new file has no diff, the answer should point to git_status: %q", result.Content)
	}
	if result := toolstest.Call(t, catalog, "git_diff", `{"path":"../other"}`); !result.IsError {
		t.Errorf("a path outside the project must be refused: %+v", result)
	}
}

func TestGitOutsideARepository(t *testing.T) {
	if _, err := exec.LookPath("git"); err != nil {
		t.Skip("git is not installed")
	}
	workspace := toolstest.Workspace(t, map[string]string{"A.java": "class A {}"})
	result := toolstest.Call(t, tools.NewCatalog(Status{workspace}), "git_status", `{}`)
	if !result.IsError || !strings.Contains(result.Content, "not a git repository") {
		t.Errorf("git_status outside a repository = %+v", result)
	}
}
