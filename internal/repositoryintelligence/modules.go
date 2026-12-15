package repositoryintelligence

import (
	"context"

	"multi_agent/internal/repositoryintelligence/internal/model"
)

// Modules returns the application modules that pass the filter.
func (e *engine) Modules(ctx context.Context, filter Filter) (Result[Module], error) {
	e.mutex.RLock()
	defer e.mutex.RUnlock()
	s, err := e.prepare(e.capabilities().Modules, filter)
	if err != nil {
		return Result[Module]{}, err
	}

	var items []Module
	for _, module := range e.knowledge.Modules() {
		if s.Module != "" && module.Name() != s.Module {
			continue
		}
		if s.Package != "" && module.BasePackage() != s.Package && !inPackage(module.BasePackage(), s.Package) {
			continue
		}
		if s.Type != "" && !inPackage(s.Type, module.BasePackage()) {
			continue
		}
		items = append(items, toModule(module, filter.Detail))
	}
	return cut(items, filter), nil
}

func toModule(module model.Module, detail Detail) Module {
	item := Module{Name: module.Name()}
	if atLeast(detail, DetailSignatures) {
		item.BasePackage = module.BasePackage()
		item.Open = module.Open()
		for _, dependency := range module.Dependencies() {
			item.Dependencies = append(item.Dependencies, dependency.Target())
			if kinds := dependency.Kinds(); len(kinds) > 0 {
				if item.DependencyKinds == nil {
					item.DependencyKinds = map[string][]string{}
				}
				item.DependencyKinds[dependency.Target()] = kinds
			}
		}
	}
	if atLeast(detail, DetailFull) {
		item.ExposedTypes = module.ExposedTypes()
	}
	return item
}
