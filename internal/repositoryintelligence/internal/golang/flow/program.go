package flow

import (
	"multi_agent/internal/repositoryintelligence/internal/golang/loader"
)

// Program returns the program the graph is built on.
func (g *CallGraph) Program() *loader.Program {
	return g.program
}
