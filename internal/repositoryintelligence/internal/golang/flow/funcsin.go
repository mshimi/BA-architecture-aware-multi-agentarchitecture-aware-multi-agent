package flow

import (
	"go/ast"
	"go/types"

	"multi_agent/internal/repositoryintelligence/internal/golang/loader"
)

// FuncsIn is FuncsOf for an expression in a known call: a parameter with
// bindings holds only the function given in that call
// (repo.Update(ctx, id, func(...) {...}) calls only that literal).
func (v *Values) FuncsIn(pkg *loader.Package, expression ast.Expr, bindings Bindings) []string {
	resolver := funcResolver{values: v, seen: map[types.Object]bool{}, bindings: bindings}
	resolver.resolve(pkg, expression, 0)
	return resolver.result
}
