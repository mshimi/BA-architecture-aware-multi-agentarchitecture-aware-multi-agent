package search

import (
	"fmt"
	"strings"
	"testing"

	"multi_agent/internal/tools"
	"multi_agent/internal/tools/toolstest"
)

func TestSearchCode(t *testing.T) {
	workspace := toolstest.Workspace(t, map[string]string{
		"src/order/OrderService.java": "class OrderService {\n    void place(Order order) { repository.save(order); }\n}\n",
		"src/cart/CartService.java":   "class CartService {\n    void add() { carts.save(cart); }\n}\n",
		"src/cart/notes.md":           "The order service saves orders.\n",
		"target/Generated.java":       "class OrderService {}\n",
		"logo.png":                    "\x89PNG\x00OrderService",
	})
	catalog := tools.NewCatalog(Code{workspace})

	plain := toolstest.Call(t, catalog, "search_code", `{"query":"orderservice"}`)
	want := "1 matches in 1 files\nsrc/order/OrderService.java:1: class OrderService {\n"
	if plain.Content != want {
		t.Errorf("search = %q\nwant    %q (case ignored; target/ and binary files left out)", plain.Content, want)
	}
	if result := toolstest.Call(t, catalog, "search_code", `{"query":"orderservice","case_sensitive":true}`); !strings.HasPrefix(result.Content, "0 matches") {
		t.Errorf("case sensitive = %q", result.Content)
	}

	regex := toolstest.Call(t, catalog, "search_code", `{"query":"\\w+\\.save\\(","regex":true,"file_pattern":"*.java"}`)
	want = "2 matches in 2 files\n" +
		"src/cart/CartService.java:2: void add() { carts.save(cart); }\n" +
		"src/order/OrderService.java:2: void place(Order order) { repository.save(order); }\n"
	if regex.Content != want {
		t.Errorf("regex = %q\nwant   %q", regex.Content, want)
	}

	folder := toolstest.Call(t, catalog, "search_code", `{"query":"save","path":"src/cart"}`)
	if !strings.HasPrefix(folder.Content, "2 matches in 2 files") || strings.Contains(folder.Content, "order/") {
		t.Errorf("folder = %q", folder.Content)
	}
	cut := toolstest.Call(t, catalog, "search_code", `{"query":"save","max_results":1}`)
	if !strings.HasPrefix(cut.Content, "3 matches in 3 files, the first 1 shown") {
		t.Errorf("cut = %q", cut.Content)
	}
	if again := toolstest.Call(t, catalog, "search_code", `{"query":"save","max_results":1}`); again.Content != cut.Content {
		t.Error("the same search must give the same answer")
	}

	for args, want := range map[string]string{
		`{"query":""}`:                   "give the text",
		`{"query":"save(","regex":true}`: "not a valid regular expression",
		`{"query":"x","path":"../"}`:     "outside the project",
	} {
		if result := toolstest.Call(t, catalog, "search_code", args); !result.IsError || !strings.Contains(result.Content, want) {
			t.Errorf("search_code %s = %+v, want an error with %q", args, result, want)
		}
	}
	if stats := catalog.Stats(); stats.Calls["search_code"] != 9 || stats.FileReads != 0 {
		t.Errorf("searches are counted as calls, not as file reads: %+v", stats)
	}
}

// importingFiles is a project of files that import a class, hits per file.
func importingFiles(files, hitsPerFile int) map[string]string {
	project := map[string]string{}
	for i := 0; i < files; i++ {
		var content strings.Builder
		content.WriteString("package com.example.demo.supplier;\n")
		for j := 0; j < hitsPerFile; j++ {
			fmt.Fprintf(&content, "import com.example.demo.supplier.Type%d;\n", j)
		}
		project[fmt.Sprintf("src/main/java/com/example/demo/m%02d/File%02d.java", i, i)] = content.String()
	}
	return project
}

func TestManyHitsGiveFileSummary(t *testing.T) {
	// 44 files: 43 with 28 imports and one with 39, 1 243 matches together.
	project := importingFiles(43, 28)
	var last strings.Builder
	last.WriteString("package x;\n")
	for j := 0; j < 39; j++ {
		fmt.Fprintf(&last, "import com.example.demo.supplier.ServiceType%d;\n", j)
	}
	project["src/main/java/com/example/demo/supplier/ServiceType.java"] = last.String()
	catalog := tools.NewCatalog(Code{toolstest.Workspace(t, project)})

	result := toolstest.Call(t, catalog, "search_code", `{"query":"^import com\\.example\\.demo\\.","regex":true,"max_results":1000}`)
	lines := strings.Split(strings.TrimSpace(result.Content), "\n")
	if lines[0] != "max_results above 200 is reduced to 200." ||
		lines[1] != "1243 matches in 44 files; too many to show the lines. The files, most matches first:" ||
		lines[2] != "src/main/java/com/example/demo/supplier/ServiceType.java: 39" ||
		len(lines) != 2+44+1 || len(result.Content) > 20*1024 || result.Truncated {
		t.Errorf("summary (%d lines, %d bytes):\n%s", len(lines), len(result.Content), result.Content)
	}
}

func TestFewHitsGiveLines(t *testing.T) {
	catalog := tools.NewCatalog(Code{toolstest.Workspace(t, importingFiles(5, 30))})
	result := toolstest.Call(t, catalog, "search_code", `{"query":"import","max_results":200}`)
	if !strings.HasPrefix(result.Content, "150 matches in 5 files\n") || strings.Count(result.Content, "\n") != 151 {
		t.Errorf("got %d lines: %.200s", strings.Count(result.Content, "\n"), result.Content)
	}
}

// TestReplayM3Search replays the search of the M3 coders of 2026-10-10,
// which put hundreds of KB into the context in one step.
func TestReplayM3Search(t *testing.T) {
	catalog := tools.NewCatalog(Code{toolstest.Workspace(t, importingFiles(120, 40))})
	result := toolstest.Call(t, catalog, "search_code", `{"query":"^import com\\.example\\.demo\\.","regex":true,"max_results":1000}`)
	if !strings.Contains(result.Content, "4800 matches in 120 files; too many to show the lines") || len(result.Content) > 20*1024 {
		t.Errorf("%d bytes: %.300s", len(result.Content), result.Content)
	}
}
