package springmodulith

import (
	"context"
	"strings"
	"testing"

	"multi_agent/internal/repositoryintelligence/internal/java/sources"
	"multi_agent/internal/repositoryintelligence/internal/java/springboot"
	"multi_agent/internal/repositoryintelligence/internal/java/springmodulith/config"
	"multi_agent/internal/repositoryintelligence/internal/java/springmodulith/discovery"
	"multi_agent/internal/repositoryintelligence/internal/java/springmodulith/violations"
	"multi_agent/internal/repositoryintelligence/internal/java/syntax"
	"multi_agent/internal/repositoryintelligence/internal/model"
	"multi_agent/internal/repositoryintelligence/internal/testsupport"
)

// TestAnswersDoNotDependOnFileOrder gives the analysis the parsed files once
// in their order and once reversed. Modules, violations, methods,
// endpoints, traces and tests must hold the same items. The lists are
// compared without their order (testsupport.CanonicalJSON): the order of
// the files is fixed when they are read, but which items are found must
// not depend on it, e.g. through "the first match wins".
func TestAnswersDoNotDependOnFileOrder(t *testing.T) {
	t.Run("java-shop", func(t *testing.T) {
		checkFileOrder(t, testsupport.WriteProject(t, testsupport.JavaShop))
	})
	for _, name := range testsupport.SampleNames("java") {
		t.Run(name, func(t *testing.T) {
			checkFileOrder(t, testsupport.SamplePath(t, name))
		})
	}
}

func checkFileOrder(t *testing.T, path string) {
	t.Helper()
	project, err := config.Detect(context.Background(), path)
	if err != nil {
		t.Fatal(err)
	}
	files, err := sources.Read(project.Java)
	if err != nil {
		t.Fatal(err)
	}
	reversed := make([]syntax.File, len(files))
	for i, file := range files {
		reversed[len(files)-1-i] = file
	}

	// The same targets for both runs, chosen from the files in their order.
	targets := traceTargets(springboot.NewCode(project.Application, files))
	forward := javaAnswers(project, files, targets)
	backward := javaAnswers(project, reversed, targets)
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

// traceTargets returns the endpoint handlers and methods spread over the
// whole list, at most 40 of each.
func traceTargets(code *springboot.Code) []model.MethodRef {
	var targets []model.MethodRef
	for _, endpoint := range spreadOf(code.Endpoints(), 40) {
		targets = append(targets, model.MethodRef{Type: endpoint.Type, Method: endpoint.Handler})
	}
	for _, method := range spreadOf(code.Methods(), 40) {
		targets = append(targets, model.MethodRef{Type: method.Type, Method: method.Name})
	}
	return targets
}

// javaAnswers runs the analysis steps on the given files, the way analyze
// does, and keeps every answer, with the trace and tests of each target.
func javaAnswers(project config.Project, files []syntax.File, targets []model.MethodRef) map[string]any {
	modules := discovery.Read(project.BasePackage, project.EffectiveStrategy(), files)
	result := map[string]any{
		"modules":    modules,
		"violations": violations.Find(modules),
	}
	code := springboot.NewCode(project.Application, files)
	result["methods"] = code.Methods()
	result["endpoints"] = code.Endpoints()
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
