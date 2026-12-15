package repositoryintelligence

import (
	"fmt"
	"strings"

	"multi_agent/internal/repositoryintelligence/internal/model"
)

// prepare checks that a question can be answered and resolves the scope.
func (e *engine) prepare(supported bool, filter Filter) (scope, error) {
	if e.knowledge == nil {
		return scope{}, ErrNotInitialized
	}
	if !supported {
		return scope{}, ErrNotSupported
	}
	if !atLeast(filter.Detail, DetailNames) {
		return scope{}, fmt.Errorf("%w: unknown detail %q", ErrInvalidFilter, filter.Detail)
	}
	if filter.Depth < 0 || filter.Limit < 0 || filter.MaxTokens < 0 {
		return scope{}, fmt.Errorf("%w: Depth, Limit and MaxTokens must not be negative", ErrInvalidFilter)
	}
	return e.resolveScope(filter.Scope)
}

// capabilities of the chosen analyzer; empty before Initialize.
func (e *engine) capabilities() model.Capabilities {
	if e.analyzer == nil {
		return model.Capabilities{}
	}
	return e.analyzer.Capabilities()
}

// findMethod turns a target into one method: an endpoint like
// "POST /api/orders" names its handler, anything else is a method name.
func (e *engine) findMethod(target string) (model.MethodRef, error) {
	for _, endpoint := range e.knowledge.Endpoints() {
		if endpoint.HTTPMethod+" "+endpoint.Path == target {
			return model.MethodRef{Type: endpoint.Type, Method: endpoint.Handler}, nil
		}
	}

	found := e.knowledge.FindMethods(target)
	switch len(found) {
	case 0:
		return model.MethodRef{}, fmt.Errorf("%w: %q", ErrNotFound, target)
	case 1:
		return found[0], nil
	}
	var names []string
	for _, method := range found {
		names = append(names, method.Type+"."+method.Method)
	}
	return model.MethodRef{}, fmt.Errorf("%w: %q matches %s", ErrAmbiguous, target, strings.Join(names, ", "))
}
