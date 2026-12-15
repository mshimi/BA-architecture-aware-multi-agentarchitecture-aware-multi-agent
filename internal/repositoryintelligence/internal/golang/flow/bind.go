package flow

import (
	"go/ast"
	"go/types"

	"multi_agent/internal/repositoryintelligence/internal/golang/loader"
)

// Bind returns the bindings of a call: the parameters of the function get
// the call's arguments, written in pkg under the caller's bindings outer.
// The last parameter of a variadic function is left unbound.
func Bind(fn loader.Func, call *ast.CallExpr, pkg *loader.Package, outer Bindings) Bindings {
	if fn.Object == nil {
		return nil
	}
	signature, ok := fn.Object.Type().(*types.Signature)
	if !ok {
		return nil
	}
	bindings := Bindings{}
	for i := 0; i < signature.Params().Len() && i < len(call.Args); i++ {
		if signature.Variadic() && i == signature.Params().Len()-1 {
			break
		}
		bindings[signature.Params().At(i)] = []Source{{Expr: call.Args[i], Pkg: pkg, Bindings: outer}}
	}
	return bindings
}
