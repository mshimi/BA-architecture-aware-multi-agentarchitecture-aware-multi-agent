package evaluation

import (
	"context"
	"encoding/json"
	"os"
	"os/exec"
	"path/filepath"
	"strings"
	"testing"
	"time"

	"multi_agent/internal/repositoryintelligence"
	"multi_agent/internal/tools"
)

func TestPlannedPaths(t *testing.T) {
	// The first plan's files and a repair's; a path as the manager may write it.
	planned := plannedPaths([]string{"src/A.java", "./src/B.java", "src/c/B.java", "src/R.java", "src/A.java"})
	if len(planned) != 4 || !planned["src/B.java"] || !planned["src/c/B.java"] || !planned["src/R.java"] {
		t.Errorf("planned: %v", planned)
	}
	// D was edited but no plan named it (a missed caller); E is a new helper.
	edited := []string{"src/A.java", "src/B.java", "src/D.java"}
	created := []string{"src/c/B.java", "src/E.java"}
	if got := strings.Join(notIn(edited, planned), ","); got != "src/D.java" {
		t.Errorf("unplanned edits: %s", got)
	}
	if got := strings.Join(notIn(created, planned), ","); got != "src/E.java" {
		t.Errorf("unplanned new: %s", got)
	}
}

// TestEvaluator checks a real Go module in a git repository: it builds,
// its test passes, one file changed and one is new.
func TestEvaluator(t *testing.T) {
	for _, program := range []string{"go", "git"} {
		if _, err := exec.LookPath(program); err != nil {
			t.Skip(program + " is not installed")
		}
	}
	root := t.TempDir()
	write := func(path, content string) {
		full := filepath.Join(root, filepath.FromSlash(path))
		os.MkdirAll(filepath.Dir(full), 0o755)
		if err := os.WriteFile(full, []byte(content), 0o644); err != nil {
			t.Fatal(err)
		}
	}
	run := func(args ...string) {
		command := exec.Command("git", args...)
		command.Dir = root
		command.Env = append(os.Environ(), "GIT_AUTHOR_NAME=t", "GIT_AUTHOR_EMAIL=t@t", "GIT_COMMITTER_NAME=t", "GIT_COMMITTER_EMAIL=t@t")
		if output, err := command.CombinedOutput(); err != nil {
			t.Fatalf("git %v: %v\n%s", args, err, output)
		}
	}
	write("go.mod", "module shop\n\ngo 1.22\n")
	write("order/order.go", "package order\n\nfunc Total(a, b int) int { return a + b }\n")
	write("order/order_test.go", "package order\n\nimport \"testing\"\n\nfunc TestTotal(t *testing.T) {\n\tif Total(1, 2) != 3 {\n\t\tt.Fatal(\"wrong\")\n\t}\n}\n")
	run("init", "-q")
	run("add", ".")
	run("commit", "-q", "-m", "start")

	workspace, err := tools.NewWorkspace(root)
	if err != nil {
		t.Fatal(err)
	}
	repo := repositoryintelligence.New(root)
	repo.Initialize(context.Background())
	evaluator := Evaluator{Workspace: workspace, Repo: repo, TestTimeout: time.Minute}
	before, _ := evaluator.Violations(context.Background())

	// The task: a comment in order.go and a new file, and build output that
	// does not count.
	write("order/order.go", "package order\n\n// Total adds.\nfunc Total(a, b int) int { return a + b }\n")
	write("order/invoice.go", "package order\n")
	write("build/out.txt", "build output")
	// What the team created, before the hidden tests are copied in.
	if created := CreatedFiles(context.Background(), workspace); strings.Join(created, ",") != "order/invoice.go" {
		t.Errorf("created: %v", created)
	}

	// A hidden test, added for the evaluation only.
	hidden := t.TempDir()
	os.MkdirAll(filepath.Join(hidden, "order"), 0o755)
	os.WriteFile(filepath.Join(hidden, "order", "hidden_test.go"),
		[]byte("package order\n\nimport \"testing\"\n\nfunc TestHidden(t *testing.T) {}\n"), 0o644)
	evaluator.HiddenTests = hidden
	evaluator.ArchitectureTests = []string{"order"} // for Go, a test class is its package

	quality := evaluator.Evaluate(context.Background(), before, []string{"order/order.go"})
	if !quality.BuildOK || quality.TestsRun != 2 || quality.TestsPassed != 2 || len(quality.NewViolations) != 0 ||
		quality.ArchitectureTestsRun != 2 || quality.ArchitectureTestsFailed != 0 {
		t.Errorf("quality: %+v", quality)
	}
	if strings.Join(quality.ChangedFiles, ",") != "order/invoice.go,order/order.go" || len(quality.UnplannedEdits) != 0 ||
		strings.Join(quality.UnplannedNew, ",") != "order/invoice.go" || quality.PlannedFiles != 1 {
		t.Errorf("changed %v, unplanned edits %v, new %v", quality.ChangedFiles, quality.UnplannedEdits, quality.UnplannedNew)
	}
	// A plain Go module has no architecture rules: not checked, no problem.
	if quality.Problem != "" || !quality.Passed() || quality.ArchitectureChecked {
		t.Errorf("problem: %s, architecture checked: %v", quality.Problem, quality.ArchitectureChecked)
	}
	encoded, _ := json.Marshal(quality)
	if !strings.Contains(string(encoded), `"BuildOK":true`) {
		t.Errorf("JSON: %s", encoded)
	}
}
