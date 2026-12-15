package flow

import (
	"go/types"
)

// IsProject is true for a function declared in a project package.
func (g *CallGraph) IsProject(object *types.Func) bool {
	return g.isProject(object)
}

// isProject is true for a function declared in a project package.
func (g *CallGraph) isProject(object *types.Func) bool {
	if object.Pkg() == nil {
		return false
	}
	_, found := g.program.Package(object.Pkg().Path())
	return found
}
