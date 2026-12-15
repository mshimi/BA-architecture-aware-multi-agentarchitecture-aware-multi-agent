package callgraph

import (
	"strings"

	"multi_agent/internal/repositoryintelligence/internal/java/lexical"
	"multi_agent/internal/repositoryintelligence/internal/java/naming"
)

// ResolveType returns the project type a type name refers to, as seen from
// inside the type fromType. Only the base type is resolved:
// "OrderService" -> "com.shop.order.OrderService", and "List<Order>" -> ""
// because List is no project type.
func (g *CallGraph) ResolveType(fromType, typeText string) string {
	return g.resolveTypeName(fromType, typeText, true)
}

// resolveTypeName is ResolveType; inherited is false for the names of
// supertypes, which are not looked up in the supertypes themselves.
func (g *CallGraph) resolveTypeName(fromType, typeText string, inherited bool) string {
	entry, found := g.types[fromType]
	if !found {
		return ""
	}
	name := lexical.BaseTypeName(typeText)

	// Like the compiler, a type nested in the class the name is written
	// in (or in a class around it) comes first: "Command" inside
	// AddCartItemUseCase is AddCartItemUseCase.Command. A type nested in a
	// supertype counts too: "ChangeState" in a class that implements
	// CityUseCase is CityUseCase.ChangeState.
	for scope := fromType; g.known[scope]; {
		if candidate := scope + "." + name; g.known[candidate] {
			return candidate
		}
		if inherited {
			if candidate := g.inheritedType(scope, name); candidate != "" {
				return candidate
			}
		}
		lastDot := strings.LastIndex(scope, ".")
		if lastDot == -1 {
			break
		}
		scope = scope[:lastDot]
	}

	resolved, _ := naming.Resolve(name, entry.file, g.known)
	return resolved
}

// inheritedType returns the type called name that is nested in a
// supertype of typeName (or in one of their supertypes), or "".
func (g *CallGraph) inheritedType(typeName, name string) string {
	queue := []string{typeName}
	seen := map[string]bool{typeName: true}
	for i := 0; i < len(queue); i++ {
		typ := g.types[queue[i]].typ
		var supertypes []string
		supertypes = append(supertypes, typ.Extends...)
		supertypes = append(supertypes, typ.Implements...)
		for _, supertype := range supertypes {
			resolved := g.resolveTypeName(queue[i], supertype, false)
			if resolved == "" || seen[resolved] {
				continue
			}
			if candidate := resolved + "." + name; g.known[candidate] {
				return candidate
			}
			seen[resolved] = true
			queue = append(queue, resolved)
		}
	}
	return ""
}
