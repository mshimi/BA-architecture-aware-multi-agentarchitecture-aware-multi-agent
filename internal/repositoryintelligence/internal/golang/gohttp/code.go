package gohttp

import (
	"multi_agent/internal/repositoryintelligence/internal/golang/flow"
	"multi_agent/internal/repositoryintelligence/internal/golang/gohttp/endpoints"
	"multi_agent/internal/repositoryintelligence/internal/golang/gohttp/testlinks"
	"multi_agent/internal/repositoryintelligence/internal/golang/gohttp/trace"
	"multi_agent/internal/repositoryintelligence/internal/golang/loader"
)

// Code answers the code questions of the model (methods, endpoints,
// traces, tests) for a Go program. The monolith and the module analyzer
// both embed it in their knowledge.
//
// The tracer and the test index are built on the first question that needs
// them.
type Code struct {
	program   *loader.Program
	graph     *flow.CallGraph
	endpoints []endpoints.Endpoint

	tracer *trace.Tracer
	tests  *testlinks.Index
}

// NewCode reads the call graph and the endpoints of a loaded program.
func NewCode(program *loader.Program) *Code {
	graph := flow.New(program)
	return &Code{program: program, graph: graph, endpoints: endpoints.Find(graph)}
}

func (c *Code) tracerOnce() *trace.Tracer {
	if c.tracer == nil {
		c.tracer = trace.New(c.graph, c.endpoints)
	}
	return c.tracer
}
