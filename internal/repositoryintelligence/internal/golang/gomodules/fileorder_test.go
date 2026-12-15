package gomodules

import (
	"strings"
	"testing"

	"multi_agent/internal/repositoryintelligence/internal/golang/gohttp"
	"multi_agent/internal/repositoryintelligence/internal/golang/gomod"
	"multi_agent/internal/repositoryintelligence/internal/golang/gomodules/discovery"
	"multi_agent/internal/repositoryintelligence/internal/golang/gomodules/violations"
	"multi_agent/internal/repositoryintelligence/internal/golang/loader"
	"multi_agent/internal/repositoryintelligence/internal/model"
	"multi_agent/internal/repositoryintelligence/internal/testsupport"
)

// TestAnswersDoNotDependOnFileOrder analyzes a loaded program once with its
// packages and files in their order and once with both reversed. Modules,
// violations, methods, endpoints, traces and tests must hold the same
// items. The lists are compared without their order
// (testsupport.CanonicalJSON): the loader sorts the packages, but which
// items are found must not depend on that order.
func TestAnswersDoNotDependOnFileOrder(t *testing.T) {
	t.Run("go-shop", func(t *testing.T) {
		checkFileOrder(t, testsupport.WriteProject(t, testsupport.GoShop))
	})
	for _, name := range testsupport.SampleNames("go") {
		t.Run(name, func(t *testing.T) {
			checkFileOrder(t, testsupport.SamplePath(t, name))
		})
	}
}

func checkFileOrder(t *testing.T, path string) {
	t.Helper()
	project, err := gomod.Read(path)
	if err != nil {
		t.Fatal(err)
	}
	program, err := loader.Load(project)
	if err != nil {
		t.Fatal(err)
	}

	// The same targets for both runs, chosen in the loaded order. The
	// answers of the first run are complete before the program is
	// reversed: the code questions build their indexes on first use.
	targets := traceTargets(gohttp.NewCode(program))
	forward := goAnswers(program, targets)
	reverse(program)
	backward := goAnswers(program, targets)

	for _, key := range sortedKeys(forward) {
		a, err := testsupport.CanonicalJSON(forward[key])
		if err != nil {
			t.Fatal(err)
		}
		b, _ := testsupport.CanonicalJSON(backward[key])
		if a != b {
			t.Errorf("%s depends on the order of the files:\n%s", key, firstDifferentLine(a, b))
		}
	}
}

// reverse turns the order of the packages, and of the files in each
// package, around.
func reverse(program *loader.Program) {
	packages := program.Packages
	for i, j := 0, len(packages)-1; i < j; i, j = i+1, j-1 {
		packages[i], packages[j] = packages[j], packages[i]
	}
	for _, pkg := range packages {
		files := pkg.Files
		for i, j := 0, len(files)-1; i < j; i, j = i+1, j-1 {
			files[i], files[j] = files[j], files[i]
		}
	}
}

// traceTargets returns the endpoint handlers and functions spread over the
// whole list, at most 40 of each.
func traceTargets(code *gohttp.Code) []model.MethodRef {
	var targets []model.MethodRef
	for _, endpoint := range spreadOf(code.Endpoints(), 40) {
		targets = append(targets, model.MethodRef{Type: endpoint.Type, Method: endpoint.Handler})
	}
	for _, method := range spreadOf(code.Methods(), 40) {
		targets = append(targets, model.MethodRef{Type: method.Type, Method: method.Name})
	}
	return targets
}

// goAnswers runs the analysis steps on the program, the way analyze does,
// and keeps every answer, with the trace and tests of each target.
func goAnswers(program *loader.Program, targets []model.MethodRef) map[string]any {
	code := gohttp.NewCode(program)
	modules := discovery.Read(program)
	result := map[string]any{
		"modules":    modules,
		"violations": violations.Find(modules),
		"methods":    code.Methods(),
		"endpoints":  code.Endpoints(),
	}
	for _, target := range targets {
		key := target.Type + "." + target.Method
		result["trace "+key] = code.Trace(target, 2, 3)
		tests, err := code.TestsFor(target)
		if err != nil {
			result["tests "+key] = "error: " + err.Error()
		} else {
			result["tests "+key] = tests
		}
	}
	return result
}

// spreadOf returns at most n items, evenly spread over the list.
func spreadOf[T any](items []T, n int) []T {
	if len(items) <= n {
		return items
	}
	var result []T
	for i := 0; i < n; i++ {
		result = append(result, items[i*len(items)/n])
	}
	return result
}

// firstDifferentLine shows the first line where two texts differ, with the
// eight lines before it, so the item it belongs to can be seen.
func firstDifferentLine(a, b string) string {
	linesA := strings.Split(a, "\n")
	linesB := strings.Split(b, "\n")
	for i := 0; i < len(linesA) && i < len(linesB); i++ {
		if linesA[i] != linesB[i] {
			start := max(i-8, 0)
			return strings.Join(linesA[start:i+1], "\n") + "\n  reversed: " + linesB[i]
		}
	}
	return "one answer is longer"
}
