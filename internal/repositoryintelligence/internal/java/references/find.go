package references

import (
	"strings"

	"multi_agent/internal/repositoryintelligence/internal/java/naming"
	"multi_agent/internal/repositoryintelligence/internal/java/syntax"
)

// Find finds which project type uses which other project
// type, the way the compiler resolves names: through imports, full names,
// the same package and wildcard imports.
//
// It works on any Java project, whatever its architecture. It cannot see a
// type that is used without its name being written, e.g. the return type
// of order.getStatus() in order.getStatus().getLabel().
func Find(files []syntax.File) []TypeReference {
	known := map[string]bool{}
	for _, file := range files {
		for _, typ := range file.Types {
			known[typ.QualifiedName] = true
		}
	}

	var references []TypeReference
	for _, file := range files {
		collector := referenceCollector{file: file, seen: map[string]bool{}}

		for _, imported := range file.Imports {
			to := imported.TypeName()
			if known[to] {
				collector.add(collector.typeAt(imported.Line), to, imported.Line, naming.ViaImport)
			}
		}

		for _, use := range file.Names {
			to, via := naming.Resolve(use.Name, file, known)
			if to != "" {
				collector.add(collector.typeAt(use.Line), to, use.Line, via)
			}
		}

		references = append(references, collector.references...)
	}
	return references
}

// referenceCollector gathers the references of one file without duplicates.
type referenceCollector struct {
	file       syntax.File
	seen       map[string]bool // "from -> to"
	references []TypeReference
}

// add records a reference, unless it is a type using itself or a type of
// its own nesting (Order using Order.Line).
func (c *referenceCollector) add(from, to string, line int, via string) {
	if from == "" || isSameFamily(from, to) {
		return
	}
	key := from + " -> " + to
	if c.seen[key] {
		return
	}
	c.seen[key] = true
	c.references = append(c.references, TypeReference{From: from, To: to, File: c.file.Path, Line: line, Via: via})
}

// typeAt returns the innermost type whose lines contain the line. Imports
// are above every type, so they belong to the first top-level type.
func (c *referenceCollector) typeAt(line int) string {
	best := ""
	bestSize := 0
	for _, typ := range c.file.Types {
		if line >= typ.StartLine && line <= typ.EndLine {
			size := typ.EndLine - typ.StartLine
			if best == "" || size < bestSize {
				best, bestSize = typ.QualifiedName, size
			}
		}
	}
	if best == "" && len(c.file.Types) > 0 {
		best = c.file.Types[0].QualifiedName
	}
	return best
}

// isSameFamily is true for a type and its nested types: Order and Order.Line.
func isSameFamily(a, b string) bool {
	return a == b || strings.HasPrefix(a, b+".") || strings.HasPrefix(b, a+".")
}
