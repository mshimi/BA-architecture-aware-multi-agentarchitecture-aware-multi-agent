package repositoryintelligence

import (
	"context"
)

// Tests returns the tests of a target that pass the filter, nearest first.
func (e *engine) Tests(ctx context.Context, target string, filter Filter) (Result[Test], error) {
	e.mutex.RLock()
	defer e.mutex.RUnlock()
	s, err := e.prepare(e.capabilities().Tests, filter)
	if err != nil {
		return Result[Test]{}, err
	}
	method, err := e.findMethod(target)
	if err != nil {
		return Result[Test]{}, err
	}
	links, err := e.knowledge.TestsFor(method)
	if err != nil {
		return Result[Test]{}, err
	}

	var items []Test
	for _, link := range links {
		if !s.contains(link.Class, link.File) || !hasKind(filter.Kinds, link.Via) || !withinDepth(filter.Depth, link.Level) {
			continue
		}
		item := Test{Class: link.Class, Method: link.Method, Level: link.Level}
		if atLeast(filter.Detail, DetailSignatures) {
			item.Via = link.Via
			item.Endpoint = link.Endpoint
		}
		if atLeast(filter.Detail, DetailFull) {
			item.File = link.File
			item.StartLine = link.StartLine
			item.EndLine = link.EndLine
		}
		items = append(items, item)
	}
	return cut(items, filter), nil
}
