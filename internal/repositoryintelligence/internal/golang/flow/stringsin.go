package flow

import (
	"go/ast"
	"go/types"

	"multi_agent/internal/repositoryintelligence/internal/golang/loader"
)

// StringsIn is StringsOf for an expression in a known call: parameters
// with bindings get only the arguments of that call.
func (v *Values) StringsIn(pkg *loader.Package, expression ast.Expr, bindings Bindings) []string {
	resolver := stringResolver{values: v, seen: map[types.Object]bool{}, partial: map[types.Object][]string{}, bindings: bindings}
	values := resolver.resolve(pkg, expression, 0)
	if len(values) == 0 {
		return []string{Unknown}
	}
	return values
}
