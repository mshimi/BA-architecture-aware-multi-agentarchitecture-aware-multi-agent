package repositoryintelligence

import (
	"context"
)

// Methods returns the production methods that pass the filter.
func (e *engine) Methods(ctx context.Context, filter Filter) (Result[Method], error) {
	e.mutex.RLock()
	defer e.mutex.RUnlock()
	s, err := e.prepare(true, filter) // every analyzer knows its methods
	if err != nil {
		return Result[Method]{}, err
	}

	var items []Method
	for _, method := range e.knowledge.Methods() {
		if !s.contains(method.Type, method.File) || !hasKind(filter.Kinds, method.Kind) {
			continue
		}
		item := Method{Type: method.Type, Name: method.Name}
		if atLeast(filter.Detail, DetailSignatures) {
			item.Kind = method.Kind
			item.Parameters = method.Parameters
			item.ReturnType = method.ReturnType
		}
		if atLeast(filter.Detail, DetailFull) {
			item.File = method.File
			item.StartLine = method.StartLine
			item.EndLine = method.EndLine
		}
		items = append(items, item)
	}
	return cut(items, filter), nil
}
