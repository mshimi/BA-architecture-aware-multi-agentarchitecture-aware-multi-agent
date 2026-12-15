package taskcontext

import (
	"context"
	"slices"
	"sort"

	ri "multi_agent/internal/repositoryintelligence"
)

// index finds types and methods by their simple names.
type index struct {
	byType     map[string][]ri.Method // qualified type → its methods, in file order
	bySimple   map[string][]string    // simple type name → qualified names
	byMethod   map[string][]string    // method name → qualified types that have it
	simpleKeys []string               // sorted, for a deterministic keyword search
}

func newIndex(methods []ri.Method) index {
	idx := index{byType: map[string][]ri.Method{}, bySimple: map[string][]string{}, byMethod: map[string][]string{}}
	for _, method := range methods {
		if _, known := idx.byType[method.Type]; !known {
			simple := simpleName(method.Type)
			idx.bySimple[simple] = append(idx.bySimple[simple], method.Type)
		}
		idx.byType[method.Type] = append(idx.byType[method.Type], method)
		if method.Kind != "constructor" && !slices.Contains(idx.byMethod[method.Name], method.Type) {
			idx.byMethod[method.Name] = append(idx.byMethod[method.Name], method.Type)
		}
	}
	for simple := range idx.bySimple {
		idx.simpleKeys = append(idx.simpleKeys, simple)
	}
	sort.Strings(idx.simpleKeys)
	return idx
}

func (idx index) hasMethod(qualified, name string) bool {
	for _, method := range idx.byType[qualified] {
		if method.Name == name {
			return true
		}
	}
	return false
}

// types turns the first candidates into context types: module, file, and
// the methods, those the task names first.
func (idx index) types(ctx context.Context, repo ri.RepositoryIntelligence, found []*candidate, maxTypes int) ([]Type, int) {
	dropped := 0
	if maxTypes > 0 && len(found) > maxTypes {
		dropped = len(found) - maxTypes
		found = found[:maxTypes]
	}
	var list []Type
	for _, candidate := range found {
		methods := idx.byType[candidate.qualified]
		item := Type{Name: candidate.qualified, Why: candidate.why, rank: candidate.rank}
		if len(methods) > 0 {
			item.File = methods[0].File
		}
		if owner, err := repo.Modules(ctx, ri.Filter{Scope: ri.Scope{Type: candidate.qualified}, Detail: ri.DetailNames}); err == nil && len(owner.Items) > 0 {
			item.Module = owner.Items[0].Name
		}
		// The named methods first, then the others in file order.
		var named, others []ri.Method
		for _, method := range methods {
			if slices.Contains(candidate.methods, method.Name) {
				named = append(named, method)
			} else {
				others = append(others, method)
			}
		}
		ordered := append(named, others...)
		if len(ordered) > maxMethodsPerType {
			item.MoreMethods = len(ordered) - maxMethodsPerType
			ordered = ordered[:maxMethodsPerType]
		}
		item.Methods = ordered
		list = append(list, item)
	}
	return list, dropped
}
