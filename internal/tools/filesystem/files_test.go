package filesystem

import (
	"fmt"
	"strings"
	"testing"

	"multi_agent/internal/tools"
	"multi_agent/internal/tools/toolstest"
)

func manyLines(n int) string {
	var text strings.Builder
	for i := 1; i <= n; i++ {
		fmt.Fprintf(&text, "line %d\r\n", i) // Windows line endings, as in real projects
	}
	return text.String()
}

func TestListFiles(t *testing.T) {
	workspace := toolstest.Workspace(t, map[string]string{
		"pom.xml":                         "<project/>",
		"src/main/java/shop/Order.java":   "class Order {}",
		"src/main/java/shop/Cart.java":    "class Cart {}",
		"src/main/resources/app.yml":      "a: 1",
		"target/classes/shop/Order.class": "x",
	})
	catalog := tools.NewCatalog(ListFiles{workspace})

	root := toolstest.Call(t, catalog, "list_files", `{}`)
	if root.Content != "2 entries\npom.xml\nsrc/\n" {
		t.Errorf("root = %q (target/ must be left out)", root.Content)
	}
	java := toolstest.Call(t, catalog, "list_files", `{"path":"src","pattern":"*.java","recursive":true}`)
	if java.Content != "2 entries\nsrc/main/java/shop/Cart.java\nsrc/main/java/shop/Order.java\n" {
		t.Errorf("java files = %q", java.Content)
	}
	cut := toolstest.Call(t, catalog, "list_files", `{"recursive":true,"max_results":1}`)
	if !strings.HasPrefix(cut.Content, "4 entries, the first 1 shown") {
		t.Errorf("a cut list should say so: %q", cut.Content)
	}
	if result := toolstest.Call(t, catalog, "list_files", `{"path":"pom.xml"}`); !result.IsError || !strings.Contains(result.Content, "read_file") {
		t.Errorf("listing a file should point to read_file: %+v", result)
	}
}

func TestReadFile(t *testing.T) {
	workspace := toolstest.Workspace(t, map[string]string{
		"src/Order.java": "class Order {\n    int total;\n}\n",
		"big.txt":        manyLines(500),
		"logo.png":       "\x89PNG\x00\x00",
	})
	catalog := tools.NewCatalog(ReadFile{workspace})

	order := toolstest.Call(t, catalog, "read_file", `{"path":"src/Order.java"}`)
	want := "src/Order.java (lines 1-3 of 3)\n1| class Order {\n2|     int total;\n3| }\n"
	if order.Content != want {
		t.Errorf("read = %q\nwant  %q", order.Content, want)
	}

	part := toolstest.Call(t, catalog, "read_file", `{"path":"big.txt","start_line":10,"end_line":12}`)
	if part.Content != "big.txt (lines 10-12 of 500)\n10| line 10\n11| line 11\n12| line 12\n... 488 more lines; call read_file with start_line 13 to read on\n" {
		t.Errorf("part = %q", part.Content)
	}
	first := toolstest.Call(t, catalog, "read_file", `{"path":"big.txt"}`)
	if !strings.Contains(first.Content, "lines 1-400 of 500") || !strings.Contains(first.Content, "start_line 401") {
		t.Errorf("a long file is read 400 lines at a time: %q", first.Content[:60])
	}

	for args, want := range map[string]string{
		`{"path":"logo.png"}`:                 "not a text file",
		`{"path":"missing.java"}`:             "search_code",
		`{"path":"src"}`:                      "list_files",
		`{"path":"../outside.txt"}`:           "outside the project",
		`{"path":"big.txt","start_line":900}`: "only 500 lines",
		`{"file":"src/Order.java"}`:           "the arguments are: end_line, path, start_line",
	} {
		if result := toolstest.Call(t, catalog, "read_file", args); !result.IsError || !strings.Contains(result.Content, want) {
			t.Errorf("read_file %s = %+v, want an error with %q", args, result, want)
		}
	}

	stats := catalog.Stats()
	if stats.FileReads != 3 || stats.UniqueFiles != 2 || stats.DuplicateReads != 1 || stats.LinesRead != 3+3+400 {
		t.Errorf("stats = reads %d, unique %d, duplicates %d, lines %d", stats.FileReads, stats.UniqueFiles, stats.DuplicateReads, stats.LinesRead)
	}
}

// javaTree is a project with modules below src/main/java/com/example/demo,
// each with files per module.
func javaTree(modules, files int) map[string]string {
	project := map[string]string{"pom.xml": "<project/>"}
	for m := 0; m < modules; m++ {
		for f := 0; f < files; f++ {
			project[fmt.Sprintf("src/main/java/com/example/demo/m%02d/F%03d.java", m, f)] = "class F {}"
		}
		project[fmt.Sprintf("src/test/java/com/example/demo/m%02d/T.java", m)] = "class T {}"
	}
	return project
}

func TestLargeListingGivesTree(t *testing.T) {
	catalog := tools.NewCatalog(ListFiles{toolstest.Workspace(t, javaTree(29, 99))}) // 2 871 + 29 + 1 = 2 901 files
	result := toolstest.Call(t, catalog, "list_files", `{"recursive":true,"max_results":1000}`)
	for _, want := range []string{
		"max_results above 400 is reduced to 400.\n",
		"2901 entries; too many to list. The folders with their files:\n",
		"./: 2901 files, 1 folders\n",
		"src/: 2900 files, 2 folders\n",
		"src/main/java/com/example/demo/: 2871 files, 29 folders\n",
		"src/main/java/com/example/demo/m00/: 99 files, 0 folders\n",
		"src/test/java/com/example/demo/: 29 files, 29 folders\n",
		"Give a path or a pattern to list the files.\n",
	} {
		if !strings.Contains(result.Content, want) {
			t.Errorf("missing %q in:\n%.600s", want, result.Content)
		}
	}
	if len(result.Content) > 20*1024 || result.Truncated {
		t.Errorf("%d bytes, truncated %v", len(result.Content), result.Truncated)
	}
}

func TestSmallRecursiveListing(t *testing.T) {
	catalog := tools.NewCatalog(ListFiles{toolstest.Workspace(t, javaTree(3, 19))}) // 61 files
	result := toolstest.Call(t, catalog, "list_files", `{"recursive":true}`)
	if !strings.HasPrefix(result.Content, "61 entries\n") || strings.Count(result.Content, "\n") != 62 {
		t.Errorf("got %.200s", result.Content)
	}
}

func TestTreeCompressesSingleChildChains(t *testing.T) {
	var files []string
	for _, module := range []string{"a", "b", "c"} {
		files = append(files, "src/main/java/com/example/demo/"+module+"/X.java")
	}
	want := "3 entries; too many to list. The folders with their files:\n" +
		"src/main/java/com/example/demo/: 3 files, 3 folders\n" +
		"src/main/java/com/example/demo/a/: 1 files, 0 folders\n" +
		"src/main/java/com/example/demo/b/: 1 files, 0 folders\n" +
		"src/main/java/com/example/demo/c/: 1 files, 0 folders\n" +
		"Give a path or a pattern to list the files.\n"
	if got := folderTree("", files); got != want {
		t.Errorf("got:\n%s\nwant:\n%s", got, want)
	}
}

func TestReadFileStopsAt20KB(t *testing.T) {
	long := strings.Repeat(strings.Repeat("y", 99)+"\n", 400) // 400 lines, 40 KB
	catalog := tools.NewCatalog(ReadFile{toolstest.Workspace(t, map[string]string{"Long.java": long})})
	result := toolstest.Call(t, catalog, "read_file", `{"path":"Long.java"}`)
	if len(result.Content) > 20*1024+200 || result.Truncated {
		t.Fatalf("%d bytes, truncated %v", len(result.Content), result.Truncated)
	}
	lines := strings.Split(strings.TrimSpace(result.Content), "\n")
	header, note := lines[0], lines[len(lines)-1]
	shown := len(lines) - 2
	if header != fmt.Sprintf("Long.java (lines 1-%d of 400)", shown) ||
		note != fmt.Sprintf("... %d more lines; call read_file with start_line %d to read on", 400-shown, shown+1) {
		t.Errorf("header %q, note %q", header, note)
	}
}
