package callgraph

import (
	"multi_agent/internal/repositoryintelligence/internal/java/syntax"
)

// MethodsNamed returns the methods of a type with the given name. There
// can be several (overloads).
func (g *CallGraph) MethodsNamed(typeName, methodName string) []syntax.Method {
	var methods []syntax.Method
	for _, method := range g.types[typeName].typ.Methods {
		if method.Name == methodName {
			methods = append(methods, method)
		}
	}
	return methods
}
