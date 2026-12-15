package trace

import (
	"go/types"

	"multi_agent/internal/repositoryintelligence/internal/golang/flow"
)

// isTest is true for a function declared in a test file.
func (t *Tracer) isTest(id string) bool {
	fn, found := t.graph.Func(id)
	return found && fn.Test
}

// complete fills in where a step's function is declared and its endpoint.
func (t *Tracer) complete(step Step, id string) Step {
	if fn, found := t.graph.Func(id); found {
		step.File = fn.File
		step.StartLine = fn.StartLine
		step.EndLine = fn.EndLine
	}
	step.Endpoint = t.endpoints[id]
	return step
}

// completeInterface fills in where an interface method is declared.
func (t *Tracer) completeInterface(step Step) Step {
	typ, found := t.types[step.Type]
	if !found || typ.Object == nil {
		return step
	}
	step.File = typ.File
	if iface, ok := typ.Object.Type().Underlying().(*types.Interface); ok {
		for i := 0; i < iface.NumMethods(); i++ {
			if method := iface.Method(i); method.Name() == step.Name {
				_, line := t.graph.Program().Position(method.Pos())
				step.StartLine, step.EndLine = line, line
			}
		}
	}
	return step
}

// ownerAndName splits a FuncID with the help of the graph: the owner is
// the package or "package.Type", the name the function.
func (t *Tracer) ownerAndName(id string) (string, string) {
	if fn, found := t.graph.Func(id); found {
		return fn.Owner(), fn.Name
	}
	return flow.SplitID(id)
}
