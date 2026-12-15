package repositoryintelligence_test

import (
	"context"
	"encoding/json"
	"fmt"
	"path/filepath"
	"sort"
	"strings"
	"testing"

	ri "multi_agent/internal/repositoryintelligence"
	"multi_agent/internal/repositoryintelligence/internal/testsupport"
	"multi_agent/internal/repositoryintelligence/taskcontext"
)

// The determinism tests analyze the same project twice, each time with a
// new Repository Intelligence, and compare every answer of the public API
// byte for byte: the experiment compares runs, so the same project must
// always give the same answers and the same TaskContext. Go changes the
// order of map iteration on every run, so a missing sort shows up here.
//
// The two small projects testsupport.JavaShop and testsupport.GoShop always
// run; the samples run when they are on this machine (see
// testsupport.SamplePath).

func TestAnswersAreTheSameOnEveryRun(t *testing.T) {
	projects := map[string]string{
		"java-shop": testsupport.WriteProject(t, testsupport.JavaShop),
		"go-shop":   testsupport.WriteProject(t, testsupport.GoShop),
	}
	for name, path := range projects {
		t.Run(name, func(t *testing.T) {
			checkSameAnswers(t, path, "Place an order and charge the payment in OrderService.")
			checkNotEmpty(t, answers(t, path, "Place an order and charge the payment in OrderService."))
		})
	}
	for _, language := range []string{"java", "go"} {
		for _, name := range testsupport.SampleNames(language) {
			t.Run(name, func(t *testing.T) {
				path := testsupport.SamplePath(t, name)
				checkSameAnswers(t, path, "Change how orders are placed and add a test for the order endpoint.")
			})
		}
	}
}

// checkSameAnswers analyzes a project twice and compares all answers.
func checkSameAnswers(t *testing.T, path, task string) {
	t.Helper()
	first := answers(t, path, task)
	second := answers(t, path, task)
	for _, key := range sortedKeys(first) {
		a, _ := json.MarshalIndent(first[key], "", "  ")
		b, _ := json.MarshalIndent(second[key], "", "  ")
		if string(a) != string(b) {
			t.Errorf("%s differs between two runs:\n%s", key, firstDifference(string(a), string(b)))
		}
	}
	checkFilePaths(t, first)
}

// answers asks a new Repository Intelligence every question. Errors are
// kept as text: they must be the same on every run too.
func answers(t *testing.T, path, task string) map[string]any {
	t.Helper()
	ctx := context.Background()
	repo := ri.New(path)
	if _, err := repo.Initialize(ctx); err != nil {
		t.Fatalf("initialize %s: %v", path, err)
	}
	result := map[string]any{}
	keep := func(key string, value any, err error) {
		if err != nil {
			value = "error: " + err.Error()
		}
		result[key] = value
	}

	full := ri.Filter{Detail: ri.DetailFull}
	modules, err := repo.Modules(ctx, full)
	keep("modules", modules, err)
	violations, err := repo.Violations(ctx, full)
	keep("violations", violations, err)
	methods, err := repo.Methods(ctx, full)
	keep("methods", methods, err)
	endpoints, err := repo.Endpoints(ctx, full)
	keep("endpoints", endpoints, err)
	users, err := repo.Trace(ctx, "OrderService", 0, 0, full) // a type: who uses it
	keep("users of OrderService", users, err)

	// Cut answers must keep the same items too.
	limited, err := repo.Methods(ctx, ri.Filter{Limit: 5})
	keep("methods with limit 5", limited, err)
	small, err := repo.Methods(ctx, ri.Filter{MaxTokens: 300})
	keep("methods within 300 tokens", small, err)
	names, err := repo.Endpoints(ctx, ri.Filter{Detail: ri.DetailNames})
	keep("endpoint names", names, err)

	// Traces and tests of the endpoint handlers and of methods spread over
	// the whole list, at most 40 of each.
	var targets []string
	for _, endpoint := range spread(endpoints.Items, 40) {
		targets = append(targets, endpoint.Type+"."+endpoint.Handler)
	}
	for _, method := range spread(methods.Items, 40) {
		targets = append(targets, method.Type+"."+method.Name)
	}
	for _, target := range targets {
		trace, err := repo.Trace(ctx, target, 2, 3, ri.Filter{})
		keep("trace "+target, trace, err)
		tests, err := repo.Tests(ctx, target, ri.Filter{})
		keep("tests "+target, tests, err)
	}

	built, err := taskcontext.Build(ctx, repo, taskcontext.Request{Task: task, Role: "coder"}, taskcontext.DefaultBudget)
	built.SnapshotID = "" // new on every Initialize
	keep("task context", built, err)
	result["task context text"] = built.Render()
	return result
}

// checkNotEmpty makes sure the small projects give real answers, so that
// comparing two runs means something: modules, a violation, endpoints,
// traces with steps, a test link and a TaskContext with types.
func checkNotEmpty(t *testing.T, result map[string]any) {
	t.Helper()
	modules, _ := result["modules"].(ri.Result[ri.Module])
	violations, _ := result["violations"].(ri.Result[ri.Violation])
	endpoints, _ := result["endpoints"].(ri.Result[ri.Endpoint])
	built, _ := result["task context"].(taskcontext.TaskContext)
	if len(modules.Items) < 2 || len(violations.Items) == 0 || len(endpoints.Items) != 2 || len(built.Types) == 0 {
		t.Errorf("too little to compare: %d modules, %d violations, %d endpoints, %d context types",
			len(modules.Items), len(violations.Items), len(endpoints.Items), len(built.Types))
	}
	traced, tested := 0, 0
	for key, value := range result {
		if trace, ok := value.(ri.TraceResult); ok && strings.HasPrefix(key, "trace ") && len(trace.Callees)+len(trace.Callers) > 0 {
			traced++
		}
		if tests, ok := value.(ri.Result[ri.Test]); ok && strings.HasPrefix(key, "tests ") && len(tests.Items) > 0 {
			tested++
		}
	}
	if traced == 0 || tested == 0 {
		t.Errorf("too little to compare: %d traces with steps, %d targets with tests", traced, tested)
	}
}

// spread returns at most n items, evenly spread over the list.
func spread[T any](items []T, n int) []T {
	if len(items) <= n {
		return items
	}
	var result []T
	for i := 0; i < n; i++ {
		result = append(result, items[i*len(items)/n])
	}
	return result
}

// checkFilePaths checks that every file in the answers is written relative
// to the project root with forward slashes, the same on every system.
func checkFilePaths(t *testing.T, answers map[string]any) {
	t.Helper()
	data, err := json.Marshal(answers)
	if err != nil {
		t.Fatal(err)
	}
	var decoded any
	if err := json.Unmarshal(data, &decoded); err != nil {
		t.Fatal(err)
	}
	var bad []string
	var walk func(key string, value any)
	walk = func(key string, value any) {
		switch v := value.(type) {
		case map[string]any:
			for k, item := range v {
				walk(k, item)
			}
		case []any:
			for _, item := range v {
				walk(key, item)
			}
		case string:
			if (key == "File" || key == "Files") && isSystemPath(v) {
				bad = append(bad, key+": "+v)
			}
		}
	}
	walk("", decoded)
	if len(bad) > 0 {
		if len(bad) > 5 {
			bad = bad[:5]
		}
		t.Errorf("file paths must be relative with forward slashes, found:\n%s", strings.Join(bad, "\n"))
	}
}

// isSystemPath is true for a path with a backslash or an absolute path.
func isSystemPath(path string) bool {
	return strings.Contains(path, `\`) || filepath.IsAbs(path) || strings.HasPrefix(path, "/") ||
		(len(path) > 1 && path[1] == ':')
}

func sortedKeys(m map[string]any) []string {
	keys := make([]string, 0, len(m))
	for key := range m {
		keys = append(keys, key)
	}
	sort.Strings(keys)
	return keys
}

// firstDifference shows the first line where two texts differ.
func firstDifference(a, b string) string {
	linesA := strings.Split(a, "\n")
	linesB := strings.Split(b, "\n")
	for i := 0; i < len(linesA) && i < len(linesB); i++ {
		if linesA[i] != linesB[i] {
			return fmt.Sprintf("line %d:\n  first run:  %s\n  second run: %s", i+1, linesA[i], linesB[i])
		}
	}
	return fmt.Sprintf("one answer is longer: %d and %d lines", len(linesA), len(linesB))
}
