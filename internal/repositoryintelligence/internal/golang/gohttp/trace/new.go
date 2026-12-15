package trace

import (
	"strings"

	"multi_agent/internal/repositoryintelligence/internal/golang/flow"
	"multi_agent/internal/repositoryintelligence/internal/golang/gohttp/endpoints"
	"multi_agent/internal/repositoryintelligence/internal/golang/loader"
)

// New prepares tracing for a program and its endpoints.
func New(graph *flow.CallGraph, endpoints []endpoints.Endpoint) *Tracer {
	t := &Tracer{
		graph:     graph,
		callers:   map[string][]callerRef{},
		endpoints: map[string]string{},
		types:     map[string]loader.TypeDecl{},
	}
	for _, typ := range graph.Program().Types() {
		t.types[typ.QualifiedName()] = typ
	}
	for _, endpoint := range endpoints {
		description := endpoint.HTTPMethod + " " + endpoint.Path
		if t.endpoints[endpoint.Handler] == "" {
			t.endpoints[endpoint.Handler] = description
		} else if !strings.Contains(t.endpoints[endpoint.Handler], description) {
			t.endpoints[endpoint.Handler] += ", " + description
		}
	}

	for _, id := range graph.IDs() {
		if t.isTest(id) {
			continue // tests are linked by the testlinks.Index, not traced
		}
		for _, call := range graph.Calls(id) {
			switch call.Kind {
			case flow.CallStatic, flow.CallDynamic:
				t.addCaller(call.Target, callerRef{id: id, line: call.Line})
			case flow.CallInterface:
				owner, _ := flow.SplitID(call.Target)
				for _, implementation := range graph.ImplementationsOf(call) {
					t.addCaller(implementation, callerRef{id: id, line: call.Line, through: owner})
				}
			}
		}
	}
	return t
}

func (t *Tracer) addCaller(target string, ref callerRef) {
	for _, existing := range t.callers[target] {
		if existing == ref {
			return
		}
	}
	t.callers[target] = append(t.callers[target], ref)
}
