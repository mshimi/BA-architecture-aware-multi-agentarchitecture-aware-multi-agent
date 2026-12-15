package testing

import (
	"sort"
	"strings"
)

// ClassResult is how the tests of one test class did in a run.
type ClassResult struct {
	Class  string // the full name, e.g. "com.shop.ModularityTests"; for Go the package
	Tests  int    // tests that ran
	Failed int    // tests that failed or ended with an error
}

// classesOf counts the outcomes per test class, sorted by class.
func classesOf(outcomes []testOutcome) []ClassResult {
	index := map[string]int{}
	var classes []ClassResult
	for _, outcome := range outcomes {
		name := outcome.class
		i, found := index[name]
		if !found {
			i = len(classes)
			index[name] = i
			classes = append(classes, ClassResult{Class: name})
		}
		classes[i].Tests++
		if outcome.status == "failed" || outcome.status == "error" {
			classes[i].Failed++
		}
	}
	sort.Slice(classes, func(a, b int) bool { return classes[a].Class < classes[b].Class })
	return classes
}

// simpleName is a class name without its package: "com.shop.OrderTests" →
// "OrderTests"; for Go, "shop/order" → "order".
func simpleName(class string) string {
	return class[strings.LastIndexAny(class, "./")+1:]
}
