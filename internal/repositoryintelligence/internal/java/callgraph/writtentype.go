package callgraph

import (
	"multi_agent/internal/repositoryintelligence/internal/java/syntax"
)

// writtenTypeOfArgument returns the type of an argument as written, with
// its type arguments where they are known, and the type to resolve it in.
func (g *CallGraph) writtenTypeOfArgument(typeName string, method syntax.Method, argument string, line, depth int) (string, string) {
	if argument == "" {
		return "", ""
	}
	if text, context := g.genericTypeOf(typeName, method, argument, line, depth+1); text != "" {
		return text, context
	}
	if found := g.argumentType(typeName, method, argument, line); found != "" && found != stringType {
		return found, typeName
	}
	return "", ""
}

// WrittenType returns the type of a variable, parameter or field as it is
// written ("Scenario", "List<Order>"), also for library types the project
// does not declare. It is "" when the type is not written (var, lambda).
func (g *CallGraph) WrittenType(typeName string, method syntax.Method, name string, line int) string {
	text, _ := g.genericTypeOf(typeName, method, name, line, 0)
	return text
}
