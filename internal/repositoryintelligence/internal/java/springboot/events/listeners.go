package events

import (
	"multi_agent/internal/repositoryintelligence/internal/java/callgraph"
	"multi_agent/internal/repositoryintelligence/internal/java/syntax"
)

// Listeners maps every event type to the methods that handle it:
// methods annotated as listeners, whose first parameter is the event.
func Listeners(graph *callgraph.CallGraph, files []syntax.File) map[string][]MethodRef {
	listeners := map[string][]MethodRef{}
	for _, file := range files {
		for _, typ := range file.Types {
			for _, method := range typ.Methods {
				if !IsListener(method) {
					continue
				}
				params := method.Params()
				if len(params) == 0 {
					continue
				}
				eventType := graph.ResolveType(typ.QualifiedName, params[0].Type)
				if eventType != "" {
					listeners[eventType] = append(listeners[eventType], MethodRef{Type: typ.QualifiedName, Method: method.Name, StartLine: method.StartLine})
				}
			}
		}
	}
	for eventType := range listeners {
		SortRefs(listeners[eventType])
	}
	return listeners
}
