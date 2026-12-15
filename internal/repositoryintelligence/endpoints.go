package repositoryintelligence

import (
	"context"
)

// Endpoints returns the HTTP endpoints that pass the filter.
func (e *engine) Endpoints(ctx context.Context, filter Filter) (Result[Endpoint], error) {
	e.mutex.RLock()
	defer e.mutex.RUnlock()
	s, err := e.prepare(e.capabilities().Endpoints, filter)
	if err != nil {
		return Result[Endpoint]{}, err
	}

	var items []Endpoint
	for _, endpoint := range e.knowledge.Endpoints() {
		if !s.contains(endpoint.Type, endpoint.File) || !hasKind(filter.Kinds, endpoint.HTTPMethod) {
			continue
		}
		item := Endpoint{
			HTTPMethod: endpoint.HTTPMethod,
			Path:       endpoint.Path,
			Type:       endpoint.Type,
			Handler:    endpoint.Handler,
		}
		if atLeast(filter.Detail, DetailSignatures) {
			item.Parameters = endpoint.Parameters
			item.ReturnType = endpoint.ReturnType
		}
		if atLeast(filter.Detail, DetailFull) {
			item.File = endpoint.File
			item.StartLine = endpoint.StartLine
			item.EndLine = endpoint.EndLine
		}
		items = append(items, item)
	}
	return cut(items, filter), nil
}
