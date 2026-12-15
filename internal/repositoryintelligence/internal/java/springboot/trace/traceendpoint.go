package trace

import (
	"multi_agent/internal/repositoryintelligence/internal/java/springboot/endpoints"
)

// TraceEndpoint traces an endpoint's handler method.
func (t *Tracer) TraceEndpoint(endpoint endpoints.Endpoint, options Options) Trace {
	return t.Trace(endpoint.Controller, endpoint.Handler, options)
}
