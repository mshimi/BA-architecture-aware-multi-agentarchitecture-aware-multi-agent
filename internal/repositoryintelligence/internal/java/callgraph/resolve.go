package callgraph

import (
	"multi_agent/internal/repositoryintelligence/internal/java/syntax"
)

// Resolve finds the method a call in the given method reaches. The second
// result is false when the call cannot be resolved or does not reach a
// project type (e.g. list.add(...)).
func (g *CallGraph) Resolve(typeName string, method syntax.Method, call syntax.Call) (MethodCall, bool) {
	if call.Kind != syntax.CallMethod {
		return MethodCall{}, false
	}
	receiver := g.receiverType(typeName, method, call)
	if receiver == "" {
		return MethodCall{}, false
	}

	// The method may be declared in the receiver's type or in one of its
	// project supertypes.
	for _, candidate := range g.TypeAndSupertypes(receiver) {
		if len(g.MethodsNamed(candidate, call.Name)) > 0 {
			startLine := g.SelectOverload(candidate, call.Name, typeName, method, call)
			return MethodCall{Type: candidate, Method: call.Name, Line: call.Line, Declared: true, StartLine: startLine}, true
		}
	}

	// A project type, but the method comes from a library supertype.
	return MethodCall{Type: receiver, Method: call.Name, Line: call.Line, Declared: false}, true
}
