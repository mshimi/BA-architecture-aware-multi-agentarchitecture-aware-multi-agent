package callgraph

import (
	"strings"

	"multi_agent/internal/repositoryintelligence/internal/java/syntax"
)

// SelectOverload returns the start line of the method a call reaches when
// it can be told apart from its overloads: by the number of arguments,
// then by the types of the arguments that are known. It returns 0 when the
// choice stays open (or there is no choice).
func (g *CallGraph) SelectOverload(typeName, methodName, callerType string, caller syntax.Method, call syntax.Call) int {
	methods := g.MethodsNamed(typeName, methodName)
	if len(methods) == 1 {
		return methods[0].StartLine
	}
	if call.ElementsOf != "" {
		return g.referencedOverload(typeName, methods, callerType, caller, call)
	}
	var byCount []syntax.Method
	for _, method := range methods {
		params := method.Params()
		if len(params) == len(call.Arguments) || (len(params) > 0 && strings.HasSuffix(params[len(params)-1].Type, "...") && len(call.Arguments) >= len(params)-1) {
			byCount = append(byCount, method)
		}
	}
	if len(byCount) == 1 {
		return byCount[0].StartLine
	}

	var byType []syntax.Method
	for _, method := range byCount {
		if g.argumentsFit(typeName, method, callerType, caller, call) {
			byType = append(byType, method)
		}
	}
	if len(byType) == 1 {
		return byType[0].StartLine
	}

	// Like the compiler, a method with a fixed number of parameters wins
	// over a varargs one: t(Key) before t(Key, Object...) for t(key).
	var fixed []syntax.Method
	for _, method := range byType {
		params := method.Params()
		if len(params) == len(call.Arguments) && (len(params) == 0 || !strings.HasSuffix(params[len(params)-1].Type, "...")) {
			fixed = append(fixed, method)
		}
	}
	if len(fixed) == 1 && len(fixed) < len(byType) {
		return fixed[0].StartLine
	}
	return 0
}

// referencedOverload picks the overload a method reference such as
// this::status reaches: the one with one parameter that takes an element
// of the stream it is applied to. It returns 0 when that is not certain.
func (g *CallGraph) referencedOverload(typeName string, methods []syntax.Method, callerType string, caller syntax.Method, call syntax.Call) int {
	elements := syntax.WithoutElementSteps(call.ElementsOf)
	element := g.mappedElementType(callerType, caller, elements, call.Line)
	if element == "" {
		element = g.elementTypeOf(callerType, caller, elements, call.Line)
	}
	if element == "" {
		return 0
	}
	found := 0
	for _, method := range methods {
		params := method.Params()
		if len(params) == 1 && has(g.TypeAndSupertypes(element), g.ResolveType(typeName, params[0].Type)) {
			if found != 0 {
				return 0 // two fit
			}
			found = method.StartLine
		}
	}
	return found
}

// argumentsFit is false when a known argument type does not fit the
// parameter: a ReserveDepartureUseCase.Command is no ConfirmBookingUseCase.Command.
func (g *CallGraph) argumentsFit(typeName string, method syntax.Method, callerType string, caller syntax.Method, call syntax.Call) bool {
	params := method.Params()
	for i, argument := range call.Arguments {
		if i >= len(params) {
			break
		}
		if !g.argumentFits(typeName, method, params[i], callerType, caller, argument, call.Line) {
			return false
		}
	}
	return true
}
