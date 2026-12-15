package expressions

import (
	"strings"

	"multi_agent/internal/repositoryintelligence/internal/java/callgraph"
)

// ConstantValue finds the initializer of a field named in code: "BASE" in
// the class (or a class it is nested in or extends), or "Paths.ORDERS" in
// another class. It also returns the class that declares the field, where
// the initializer must be read: ORDERS = API + "/orders" uses Paths.API.
func ConstantValue(graph *callgraph.CallGraph, typeName, name string) (string, string, bool) {
	owner := typeName
	fieldName := name
	if lastDot := strings.LastIndex(name, "."); lastDot != -1 {
		owner = graph.ResolveType(typeName, name[:lastDot])
		fieldName = name[lastDot+1:]
		if owner == "" {
			return "", "", false
		}
	}

	// The field may be declared in an enclosing class or a supertype.
	candidates := graph.TypeAndSupertypes(owner)
	for outer := owner; strings.Contains(outer, "."); {
		outer = outer[:strings.LastIndex(outer, ".")]
		candidates = append(candidates, outer)
	}
	for _, candidate := range candidates {
		typ, _, found := graph.Type(candidate)
		if !found {
			continue
		}
		for _, field := range typ.Fields {
			if field.Name == fieldName && field.Initializer != "" {
				return field.Initializer, candidate, true
			}
		}
	}
	return "", "", false
}
