package callgraph

import (
	"sort"
)

// TypeNames returns the qualified names of all project types, sorted.
func (g *CallGraph) TypeNames() []string {
	names := make([]string, 0, len(g.types))
	for name := range g.types {
		names = append(names, name)
	}
	sort.Strings(names)
	return names
}
