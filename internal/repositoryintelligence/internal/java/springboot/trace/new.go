package trace

import (
	"strings"

	"multi_agent/internal/repositoryintelligence/internal/java/callgraph"
	"multi_agent/internal/repositoryintelligence/internal/java/springboot/endpoints"
	"multi_agent/internal/repositoryintelligence/internal/java/springboot/events"
	"multi_agent/internal/repositoryintelligence/internal/java/syntax"
)

// New prepares tracing for a project's parsed files and its endpoints
// (endpoints.Find, with the placeholders resolved by endpoints.Resolve).
func New(files []syntax.File, endpoints []endpoints.Endpoint) *Tracer {
	t := &Tracer{
		graph:      callgraph.New(files),
		callers:    map[string][]events.MethodRef{},
		publishers: map[string][]events.MethodRef{},
		endpoints:  map[string]string{},
	}
	t.listeners = events.Listeners(t.graph, files)

	for _, endpoint := range endpoints {
		key := endpoint.Controller + "." + endpoint.Handler
		description := endpoint.HTTPMethod + " " + endpoint.Path
		if t.endpoints[key] == "" {
			t.endpoints[key] = description
		} else if !strings.Contains(t.endpoints[key], description) {
			t.endpoints[key] += ", " + description // one handler for several endpoints
		}
	}

	for _, file := range files {
		for _, typ := range file.Types {
			for _, method := range typ.Methods {
				t.indexCalls(typ.QualifiedName, method)
			}
		}
	}
	for key := range t.callers {
		events.SortRefs(t.callers[key])
	}
	for key := range t.publishers {
		events.SortRefs(t.publishers[key])
	}
	return t
}

// indexCalls records, for every call of a method, that the method is a
// caller of the target; and for every published event, that it publishes it.
func (t *Tracer) indexCalls(typeName string, method syntax.Method) {
	publishes := events.Publishes(method)

	for _, call := range method.Calls {
		caller := events.MethodRef{Type: typeName, Method: method.Name, Line: call.Line}

		if call.Kind == syntax.CallNew {
			if publishes {
				if eventType := t.graph.ResolveType(typeName, call.Name); eventType != "" {
					t.publishers[eventType] = appendOnce(t.publishers[eventType], caller)
				}
			}
			continue
		}

		target, found := t.graph.Resolve(typeName, method, call)
		if found && target.Declared {
			key := target.Type + "." + target.Method
			t.callers[key] = appendOnce(t.callers[key], caller)
		}
	}
}

// appendOnce adds a reference unless the same method is already listed;
// the first (earliest) line is kept.
func appendOnce(refs []events.MethodRef, ref events.MethodRef) []events.MethodRef {
	for _, existing := range refs {
		if existing.Type == ref.Type && existing.Method == ref.Method {
			return refs
		}
	}
	return append(refs, ref)
}
