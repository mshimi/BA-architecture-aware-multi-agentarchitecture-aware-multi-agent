package callgraph

import (
	"multi_agent/internal/repositoryintelligence/internal/java/syntax"
)

// Type returns a project type by its qualified name.
func (g *CallGraph) Type(name string) (syntax.Type, syntax.File, bool) {
	entry, found := g.types[name]
	return entry.typ, entry.file, found
}
