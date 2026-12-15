package flow

import (
	"multi_agent/internal/repositoryintelligence/internal/golang/loader"
)

// Func returns the function with an ID.
func (g *CallGraph) Func(id string) (loader.Func, bool) {
	fn, found := g.funcs[id]
	return fn, found
}
