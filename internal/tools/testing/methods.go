package testing

import (
	"sort"
	"strings"
)

// MethodResult is how one test method did in a run.
type MethodResult struct {
	Class   string // the full name, e.g. "com.example.demo.BenchmarkZ1ABehaviorTests"; for Go the package
	Method  string // "p4_figuresReachTheCard"; a parameterized test's parameters are left off
	Status  string // "passed", "failed" (an assertion), "error" (an exception), "skipped"
	Message string // why it failed, as run_tests shows it: the first lines
	Text    string // why it failed, whole: the evaluation's evidence
}

// methodsOf lists the outcomes per test method, sorted by class and method.
func methodsOf(outcomes []testOutcome) []MethodResult {
	var methods []MethodResult
	for _, outcome := range outcomes {
		methods = append(methods, MethodResult{
			Class:   outcome.class,
			Method:  methodName(outcome),
			Status:  outcome.status,
			Message: outcome.message,
			Text:    outcome.full,
		})
	}
	sort.Slice(methods, func(a, b int) bool {
		if methods[a].Class != methods[b].Class {
			return methods[a].Class < methods[b].Class
		}
		return methods[a].Method < methods[b].Method
	})
	return methods
}

// methodName is the test's own name: what follows the class in
// "class#method", without the parameters or the index surefire adds to a
// parameterized test ("places(String)", "places[1]").
func methodName(outcome testOutcome) string {
	name := outcome.name
	if i := strings.LastIndex(name, "#"); i >= 0 {
		name = name[i+1:]
	} else if i := strings.LastIndex(name, "/"); i >= 0 {
		name = name[i+1:] // Go: "shop/order/TestPlace"
	}
	if i := strings.IndexAny(name, "([{"); i > 0 {
		name = name[:i]
	}
	return strings.TrimSpace(name)
}
