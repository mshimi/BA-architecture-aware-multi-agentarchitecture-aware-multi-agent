package endpoints

import (
	"strings"

	"multi_agent/internal/repositoryintelligence/internal/java/callgraph"
	"multi_agent/internal/repositoryintelligence/internal/java/springboot/expressions"
	"multi_agent/internal/repositoryintelligence/internal/java/syntax"
)

// pathReader reads the paths of mapping annotations. The call graph, which
// finds constants, is only built when a path uses one.
type pathReader struct {
	files []syntax.File
	graph *callgraph.CallGraph
}

// mappingPaths returns the paths of a mapping annotation written in the
// type typeName. They may be given as the unnamed value, as value = ...,
// or as path = ..., and may be a list. Without a path the result is one
// empty path.
func (r *pathReader) mappingPaths(typeName string, annotation syntax.Annotation) []string {
	values := annotation.RawValues()
	written := values["value"]
	if len(written) == 0 {
		written = values["path"]
	}
	var paths []string
	for _, raw := range written {
		paths = append(paths, r.pathValue(typeName, raw))
	}
	if len(paths) == 0 {
		paths = []string{""}
	}
	return paths
}

// pathValue returns the value of one path as written: a string, a
// constant, or a sum of them. A path that cannot be evaluated is kept as
// written, without quotes.
func (r *pathReader) pathValue(typeName, raw string) string {
	if isStringLiteral(raw) {
		return raw[1 : len(raw)-1]
	}
	if r.graph == nil {
		r.graph = callgraph.New(r.files)
	}
	if value, found := constantString(r.graph, typeName, raw, 0); found {
		return value
	}
	return strings.Trim(raw, `"`)
}

// constantString evaluates a string made of literals and constants:
// BASE + "/{id}" with BASE = "/api/orders" gives "/api/orders/{id}".
func constantString(graph *callgraph.CallGraph, typeName, expression string, depth int) (string, bool) {
	if depth > expressions.MaxValueDepth {
		return "", false
	}
	var result strings.Builder
	for _, part := range expressions.SplitConcatenation(expression) {
		part = strings.TrimSpace(part)
		if isStringLiteral(part) {
			result.WriteString(part[1 : len(part)-1])
			continue
		}
		value, owner, found := expressions.ConstantValue(graph, typeName, part)
		if !found {
			return "", false
		}
		text, ok := constantString(graph, owner, value, depth+1)
		if !ok {
			return "", false
		}
		result.WriteString(text)
	}
	return result.String(), true
}

// isStringLiteral is true for one string literal: "/orders".
func isStringLiteral(text string) bool {
	if len(text) < 2 || text[0] != '"' || text[len(text)-1] != '"' {
		return false
	}
	return !strings.Contains(text[1:len(text)-1], `"`)
}

// joinPath joins a class path and a method path with single slashes:
// ("/api/orders", "/{id}") -> "/api/orders/{id}", ("", "") -> "/".
func joinPath(prefix, path string) string {
	var parts []string
	for _, part := range []string{prefix, path} {
		part = strings.Trim(strings.TrimSpace(part), "/")
		if part != "" {
			parts = append(parts, part)
		}
	}
	return "/" + strings.Join(parts, "/")
}
