package build

import (
	"os"
	"os/exec"
	"path/filepath"
	"runtime"
	"strings"
	"testing"

	"multi_agent/internal/tools"
	"multi_agent/internal/tools/toolstest"
)

func TestDetect(t *testing.T) {
	wrapper := "mvnw"
	if runtime.GOOS == "windows" {
		wrapper = "mvnw.cmd"
	}
	tests := []struct {
		files   map[string]string
		name    string
		program string
	}{
		{map[string]string{"pom.xml": ""}, "maven", "mvn"},
		{map[string]string{"pom.xml": "", wrapper: ""}, "maven", wrapper},
		{map[string]string{"build.gradle.kts": ""}, "gradle", "gradle"},
		{map[string]string{"go.mod": "module x"}, "go", "go"},
	}
	for _, test := range tests {
		workspace := toolstest.Workspace(t, test.files)
		system, message := Detect(workspace.Root())
		if message != "" || system.Name != test.name || filepath.Base(system.Program) != test.program {
			t.Errorf("%v: got %+v %q, want %s %s", test.files, system, message, test.name, test.program)
		}
	}
	// A go.work workspace: "./..." would find only the root module.
	if system, _ := Detect(toolstest.Workspace(t, map[string]string{"go.mod": "", "go.work": ""}).Root()); system.Packages != "work" {
		t.Errorf("go.work: got %+v", system)
	}
	if _, message := Detect(toolstest.Workspace(t, map[string]string{"README.md": ""}).Root()); message == "" {
		t.Error("a project without a build file must be refused")
	}
}

func TestCompilerErrors(t *testing.T) {
	workspace := toolstest.Workspace(t, map[string]string{"go.mod": "module x"})
	root := workspace.Root()
	abs := filepath.Join(root, "src", "main", "java", "A.java")
	output := strings.Join([]string{
		"[INFO] Compiling 3 source files",
		"[ERROR] " + abs + ":[12,8] cannot find symbol",
		"  symbol:   method getIdd()",
		"  location: variable hold of type example.Hold",
		"[ERROR] " + abs + ":[12,8] cannot find symbol", // Maven prints them twice
		"[ERROR]   symbol:   method getIdd()",
		"[ERROR]   location: variable hold of type example.Hold",
		"[ERROR] -> [Help 1]",
		abs + ":7: error: ';' expected",
		"vet.exe: order\\a.go:3:23: undefined: x",
		"./cart/b.go:5:2: declared and not used: y",
		"./cart/b.go:9:2: too many errors",
	}, "\n")
	var got []string
	for _, problem := range CompilerErrors(output, workspace) {
		got = append(got, problem.String())
	}
	want := []string{
		"src/main/java/A.java:12:8: cannot find symbol; symbol: method getIdd(); location: variable hold of type example.Hold",
		"src/main/java/A.java:7: ';' expected",
		"order/a.go:3:23: undefined: x",
		"cart/b.go:5:2: declared and not used: y",
	}
	if runtime.GOOS != "windows" {
		want[2] = "order\\a.go:3:23: undefined: x" // a backslash is a file name character there
	}
	if strings.Join(got, "\n") != strings.Join(want, "\n") {
		t.Errorf("got\n%s\nwant\n%s", strings.Join(got, "\n"), strings.Join(want, "\n"))
	}

	// Maven on Windows writes paths as /C:/Users/...
	if runtime.GOOS == "windows" {
		mavenPath := "/" + filepath.ToSlash(abs)
		errors := CompilerErrors("[ERROR] "+mavenPath+":[3,1] class, interface, enum, or record expected", workspace)
		if len(errors) != 1 || errors[0].File != "src/main/java/A.java" {
			t.Errorf("Windows Maven path: %+v", errors)
		}
	}
}

func TestWithoutColors(t *testing.T) {
	if got := WithoutColors("\x1b[35mdatabase.go:57\x1b[0m [31m[error] [0mfailed list[i]"); got != "database.go:57 [error] failed list[i]" {
		t.Errorf("got %q", got)
	}
}

func TestValidateWithGo(t *testing.T) {
	if _, err := exec.LookPath("go"); err != nil {
		t.Skip("go is not installed")
	}
	workspace := toolstest.Workspace(t, map[string]string{
		"go.mod":       "module sample\n\ngo 1.22\n",
		"cart/cart.go": "package cart\n\nfunc Add(a, b int) int { return a + b }\n",
		// go vet would complain about this; it compiles, so the build is ok.
		"cart/format.go":    "package cart\n\nimport \"fmt\"\n\nfunc Format() string { return fmt.Sprintf(\"%d\", \"x\") }\n",
		"cart/cart_test.go": "package cart\n\nimport \"testing\"\n\nfunc TestAdd(t *testing.T) {}\n",
	})
	catalog := tools.NewCatalog(Validate{workspace})
	if ok := toolstest.Call(t, catalog, "build_validate", `{}`); ok.Content != "build ok (go): main and test code compile\n" {
		t.Errorf("build_validate: %s", ok.Content)
	}

	broken := filepath.Join(workspace.Root(), "cart", "cart.go")
	if err := os.WriteFile(broken, []byte("package cart\n\nfunc Add(a, b int) int { return a + c }\n"), 0o644); err != nil {
		t.Fatal(err)
	}
	result := toolstest.Call(t, catalog, "build_validate", `{}`)
	if !strings.Contains(result.Content, "build failed (go)\n1 compiler errors\ncart/cart.go:3:37: undefined: c") {
		t.Errorf("build_validate on broken code:\n%s", result.Content)
	}
}

func TestValidateWithoutBuildFile(t *testing.T) {
	result := toolstest.Call(t, tools.NewCatalog(Validate{toolstest.Workspace(t, nil)}), "build_validate", `{}`)
	if !result.IsError || !strings.Contains(result.Content, "pom.xml") {
		t.Errorf("no build file: %+v", result)
	}
}

func TestOutputTailIsBounded(t *testing.T) {
	// 30 lines of 10 KB each: the 30 lines alone would be 300 KB.
	output := strings.Repeat(strings.Repeat("z", 10*1024)+"\n", 30)
	var text strings.Builder
	WriteOutputTail(&text, output)
	if text.Len() > 21*1024 || !strings.Contains(text.String(), "KB of these lines were left out") {
		t.Errorf("%d bytes: %.120s", text.Len(), text.String())
	}
	var short strings.Builder
	WriteOutputTail(&short, "a\nb\n")
	if short.String() != "the last 2 lines of the output:\n\ta\n\tb\n" {
		t.Errorf("short output: %q", short.String())
	}
}
