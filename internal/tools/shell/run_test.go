package shell

import (
	"os/exec"
	"strings"
	"testing"

	"multi_agent/internal/tools"
	"multi_agent/internal/tools/toolstest"
)

func defaultRule(t *testing.T, program string) Rule {
	t.Helper()
	rule, found := RunCommand{}.rule(program)
	if !found {
		t.Fatalf("no rule for %s", program)
	}
	return rule
}

func TestRuleCheck(t *testing.T) {
	tests := []struct {
		program string
		args    []string
		refused string // part of the message; empty when allowed
	}{
		{"go", []string{"vet", "./..."}, ""},
		{"go", []string{"test", "-run", "TestA/sub", "./order/..."}, ""},
		{"go", []string{"mod", "why", "github.com/lib/pq"}, ""},
		{"go", []string{"run", "."}, "first argument"},
		{"go", nil, "first argument"},
		{"go", []string{"test", "-exec", "x", "./..."}, "-exec is not allowed"},
		{"go", []string{"test", "--toolexec=x"}, "--toolexec=x is not allowed"},
		{"go", []string{"env", "-w", "GOFLAGS=-x"}, "-w is not allowed"},
		{"go", []string{"build", "-o", "/tmp/app", "."}, "outside the project"},
		{"go", []string{"build", "-o=../app", "."}, "outside the project"},
		{"go", []string{"list", `C:\Windows`}, "outside the project"},
		{"gofmt", []string{"-l", "."}, ""},
		{"git", []string{"log", "--oneline", "-5", "HEAD..main"}, ""},
		{"git", []string{"log", "-p", "src/Order.java"}, ""},
		{"git", []string{"push"}, "first argument"},
		{"git", []string{"-c", "core.pager=x", "log"}, "first argument"},
		{"git", []string{"diff", "--ext-diff"}, "not allowed"},
		{"git", []string{"log", "--output=log.txt"}, "not allowed"},
		{"mvn", []string{"-q", "dependency:tree", "-Dincludes=org.springframework"}, ""},
		{"mvn", []string{"-pl", "order", "-am", "test", "-Dtest=OrderTest#places"}, ""},
		{"mvn", []string{"-q", "spotless:apply"}, ""},
		{"gradle", []string{"spotlessApply"}, ""},
		{"mvn", []string{"exec:exec"}, "not allowed with mvn"},
		{"mvn", []string{"test", "-Dmaven.repo.local=/tmp/repo"}, "outside the project"},
		{"gradle", []string{":order:test", "--tests", "OrderTest"}, ""},
		{"gradle", []string{"dependencies"}, ""},
		{"gradle", []string{"publish"}, "not allowed with gradle"},
		{"gradle", []string{"--init-script", "x.gradle", "build"}, "not allowed"},
	}
	for _, test := range tests {
		message := defaultRule(t, test.program).check(test.args)
		switch {
		case test.refused == "" && message != "":
			t.Errorf("%s %v should be allowed: %s", test.program, test.args, message)
		case test.refused != "" && !strings.Contains(message, test.refused):
			t.Errorf("%s %v: want a message with %q, got %q", test.program, test.args, test.refused, message)
		}
	}
}

func TestRunCommandRefuses(t *testing.T) {
	catalog := tools.NewCatalog(RunCommand{Workspace: toolstest.Workspace(t, nil)})
	for args, want := range map[string]string{
		`{"command":"rm","args":["-rf","."]}`: `"rm" may not run`,
		`{"command":"go vet ./..."}`:          "may not run",
		`{"command":"git","args":["push"]}`:   "first argument",
		`{"args":["status"]}`:                 "command",
	} {
		result := toolstest.Call(t, catalog, "run_command", args)
		if !result.IsError || !strings.Contains(result.Content, want) {
			t.Errorf("%s: want an error with %q, got %+v", args, want, result)
		}
	}
}

func TestRunCommandWithGo(t *testing.T) {
	if _, err := exec.LookPath("go"); err != nil {
		t.Skip("go is not installed")
	}
	workspace := toolstest.Workspace(t, map[string]string{
		"go.mod":       "module sample\n\ngo 1.22\n",
		"cart/cart.go": "package cart\n\nimport \"fmt\"\n\nfunc Format() string { return fmt.Sprintf(\"%d\", \"x\") }\n",
	})
	changes := 0
	catalog := tools.NewCatalog(RunCommand{Workspace: workspace, AfterChange: func() { changes++ }})

	list := toolstest.Call(t, catalog, "run_command", `{"command":"go","args":["list","./..."]}`)
	if list.IsError || list.Content != "$ go list ./...\nexit code 0\nsample/cart\n" {
		t.Errorf("go list:\n%s", list.Content)
	}
	vet := toolstest.Call(t, catalog, "run_command", `{"command":"go","args":["vet","./..."]}`)
	if vet.IsError || !strings.Contains(vet.Content, "exit code 1\nstderr:\n") || !strings.Contains(vet.Content, "wrong type string") {
		t.Errorf("go vet:\n%s", vet.Content)
	}
	if changes != 2 {
		t.Errorf("AfterChange was called %d times, want 2", changes)
	}
}

func TestRunCommandStopsAfterTimeout(t *testing.T) {
	if _, err := exec.LookPath("go"); err != nil {
		t.Skip("go is not installed")
	}
	workspace := toolstest.Workspace(t, map[string]string{
		"go.mod": "module sample\n\ngo 1.22\n",
		"slow_test.go": "package sample\n\nimport (\n\t\"testing\"\n\t\"time\"\n)\n\n" +
			"func TestSlow(t *testing.T) { time.Sleep(time.Minute) }\n",
	})
	// Compile first, so the one second of the timeout is spent in the test.
	catalog := tools.NewCatalog(RunCommand{Workspace: workspace})
	toolstest.Call(t, catalog, "run_command", `{"command":"go","args":["vet","./..."]}`)
	result := toolstest.Call(t, catalog, "run_command", `{"command":"go","args":["test","./..."],"timeout_seconds":3}`)
	if !result.IsError || !strings.Contains(result.Content, "stopped after 3s") {
		t.Errorf("want a stopped command, got %+v", result)
	}
}

func TestRunCommandWithGit(t *testing.T) {
	if _, err := exec.LookPath("git"); err != nil {
		t.Skip("git is not installed")
	}
	catalog := tools.NewCatalog(RunCommand{Workspace: toolstest.Workspace(t, map[string]string{"a.txt": "a"})})
	result := toolstest.Call(t, catalog, "run_command", `{"command":"git","args":["log"]}`)
	if result.IsError || !strings.Contains(result.Content, "exit code 128\nstderr:\n") || !strings.Contains(result.Content, "not a git repository") {
		t.Errorf("git log outside a repository:\n%s", result.Content)
	}
}
