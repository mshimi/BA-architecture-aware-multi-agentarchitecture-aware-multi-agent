package testlinks

import (
	"sort"

	"multi_agent/internal/repositoryintelligence/internal/java/callgraph"
	"multi_agent/internal/repositoryintelligence/internal/java/lexical"
	"multi_agent/internal/repositoryintelligence/internal/java/springboot/endpoints"
	"multi_agent/internal/repositoryintelligence/internal/java/springboot/events"
	"multi_agent/internal/repositoryintelligence/internal/java/syntax"
)

// testAnnotations mark JUnit test methods (JUnit 4 and 5).
var testAnnotations = map[string]bool{
	"Test":              true,
	"ParameterizedTest": true,
	"RepeatedTest":      true,
	"TestFactory":       true,
	"TestTemplate":      true,
}

// New finds the test methods in the test files and follows each one
// through the calls it makes, up to maxLevel levels deep. The endpoints are
// the production endpoints (endpoints.Find, with the placeholders resolved
// by endpoints.Resolve); a test request reaches the matching one.
func New(sources, tests []syntax.File, endpoints []endpoints.Endpoint, maxLevel int) *Index {
	var all []syntax.File
	all = append(all, sources...)
	all = append(all, tests...)

	production := map[string]bool{}
	for _, file := range sources {
		for _, typ := range file.Types {
			production[typ.QualifiedName] = true
		}
	}

	index := &Index{byMethod: map[string][]Link{}}
	graph := callgraph.New(all)
	finder := testFinder{
		graph:      graph,
		production: production,
		endpoints:  sortedEndpoints(endpoints),
		maxLevel:   maxLevel,
		index:      index,
		listeners:  events.Listeners(graph, sources),
	}

	for _, file := range tests {
		for _, typ := range file.Types {
			for _, method := range typ.Methods {
				if !isTest(method) {
					continue
				}
				test := Test{
					Class:     typ.QualifiedName,
					Method:    method.Name,
					File:      file.Path,
					StartLine: method.StartLine,
					EndLine:   method.EndLine,
				}
				index.tests = append(index.tests, test)
				finder.follow(test, typ, method)
			}
		}
	}

	for key := range index.byMethod {
		sortLinks(index.byMethod[key])
	}
	return index
}

func isTest(method syntax.Method) bool {
	for _, annotation := range method.Annotations {
		if testAnnotations[lexical.LastPart(annotation.Name)] {
			return true
		}
	}
	return false
}

// sortLinks puts the nearest tests first, then sorts by test name, so the
// result is always the same.
func sortLinks(links []Link) {
	sort.Slice(links, func(i, j int) bool {
		if links[i].Level != links[j].Level {
			return links[i].Level < links[j].Level
		}
		if links[i].Test.Class != links[j].Test.Class {
			return links[i].Test.Class < links[j].Test.Class
		}
		return links[i].Test.Method < links[j].Test.Method
	})
}

// sortedEndpoints returns a sorted copy of the endpoints. When a request
// matches two endpoints that lead to the same method at the same level,
// the link names the endpoint that is followed first; sorting makes that
// the same endpoint whatever the order of the files.
func sortedEndpoints(list []endpoints.Endpoint) []endpoints.Endpoint {
	sorted := append([]endpoints.Endpoint{}, list...)
	sort.SliceStable(sorted, func(i, j int) bool {
		a, b := sorted[i], sorted[j]
		if a.HTTPMethod != b.HTTPMethod {
			return a.HTTPMethod < b.HTTPMethod
		}
		if a.Path != b.Path {
			return a.Path < b.Path
		}
		if a.Controller != b.Controller {
			return a.Controller < b.Controller
		}
		return a.Handler < b.Handler
	})
	return sorted
}
