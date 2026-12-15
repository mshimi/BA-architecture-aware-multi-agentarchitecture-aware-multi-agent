package repositoryintelligence

import (
	"context"
)

// Violations returns the broken architecture rules that pass the filter.
func (e *engine) Violations(ctx context.Context, filter Filter) (Result[Violation], error) {
	e.mutex.RLock()
	defer e.mutex.RUnlock()
	s, err := e.prepare(e.capabilities().Violations, filter)
	if err != nil {
		return Result[Violation]{}, err
	}

	var items []Violation
	for _, violation := range e.knowledge.Violations() {
		if s.Module != "" && violation.Source() != s.Module && violation.Target() != s.Module {
			continue
		}
		if !hasKind(filter.Kinds, violation.Kind()) {
			continue
		}
		item := Violation{Kind: violation.Kind(), Source: violation.Source(), Target: violation.Target()}
		if atLeast(filter.Detail, DetailSignatures) {
			item.Message = violation.Message()
		}
		items = append(items, item)
	}
	return cut(items, filter), nil
}
