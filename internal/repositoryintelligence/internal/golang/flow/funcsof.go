package flow

import (
	"go/ast"
	"go/types"

	"multi_agent/internal/repositoryintelligence/internal/golang/loader"
)

// maxFlowDepth limits how many variables a value is followed through. A
// generated API client passes its base URL through about ten of them.
const maxFlowDepth = 16

// FuncsOf returns the project functions a function-typed expression can
// hold, as FuncIDs. A function literal is registered as a function of its
// own (CallGraph.Closure), so a callback leads to the literal, not to the
// whole function it is written in.
func (v *Values) FuncsOf(pkg *loader.Package, expression ast.Expr) []string {
	return v.FuncsIn(pkg, expression, nil)
}

type funcResolver struct {
	values   *Values
	seen     map[types.Object]bool // variables already followed, to stop on loops
	result   []string
	bindings Bindings // of the call the current expression is written in
}

func (r *funcResolver) found(id string) {
	if id != "" {
		r.result = appendOnce(r.result, id)
	}
}

// resolve follows an expression to the functions it can hold.
func (r *funcResolver) resolve(pkg *loader.Package, expression ast.Expr, depth int) {
	if expression == nil || depth > maxFlowDepth {
		return
	}
	info := pkg.Info
	switch e := expression.(type) {
	case *ast.ParenExpr:
		r.resolve(pkg, e.X, depth)
		return

	case *ast.FuncLit:
		if id, found := r.values.graph.Closure(e); found {
			r.found(id)
		}
		return

	case *ast.CallExpr:
		fun := unwrapCallee(e.Fun)
		// A conversion T(fn) keeps the function.
		if typeAndValue, found := info.Types[fun]; found && typeAndValue.IsType() && len(e.Args) == 1 {
			r.resolve(pkg, e.Args[0], depth+1)
			return
		}
		// A function that returns a function: middleware(...).
		if object := usedFunc(info, fun); object != nil && r.values.graph.isProject(object) {
			for _, returned := range r.values.Returns(objectID(object)) {
				r.resolve(returned.Pkg, returned.Expr, depth+1)
			}
		}
		return
	}

	// A project function or method used as a value.
	if object := usedFunc(info, expression); object != nil {
		if !r.values.graph.isProject(object) {
			return
		}
		id := objectID(object)
		if r.values.graph.IsInterfaceMethod(id) {
			for _, implementation := range r.values.graph.Implementations(id) {
				r.found(implementation)
			}
			return
		}
		r.found(id)
		return
	}

	// A variable: follow what flows into it.
	object := variableOf(info, expression)
	if object == nil || r.seen[object] {
		return
	}
	r.seen[object] = true
	sources, bound := r.bindings[object]
	if !bound {
		sources = r.values.Sources(object)
	}
	for _, source := range sources {
		outer := r.bindings
		if bound {
			r.bindings = source.Bindings // the argument is written in the caller
		}
		if source.RangeOver {
			r.resolveElements(source.Pkg, source.Expr, depth+1)
		} else {
			r.resolve(source.Pkg, source.Expr, depth+1)
		}
		r.bindings = outer
	}
}

// resolveElements follows the elements of a slice, array or map value.
func (r *funcResolver) resolveElements(pkg *loader.Package, expression ast.Expr, depth int) {
	if expression == nil || depth > maxFlowDepth {
		return
	}
	info := pkg.Info
	switch e := expression.(type) {
	case *ast.ParenExpr:
		r.resolveElements(pkg, e.X, depth)
		return

	case *ast.CompositeLit:
		for _, element := range e.Elts {
			if pair, ok := element.(*ast.KeyValueExpr); ok {
				element = pair.Value
			}
			r.resolve(pkg, element, depth+1)
		}
		return

	case *ast.CallExpr:
		// append(xs, a, b): the elements of xs, and a and b.
		if ident, ok := unwrapCallee(e.Fun).(*ast.Ident); ok && ident.Name == "append" && len(e.Args) > 0 {
			if _, builtin := info.Uses[ident].(*types.Builtin); builtin {
				r.resolveElements(pkg, e.Args[0], depth+1)
				for _, argument := range e.Args[1:] {
					if e.Ellipsis.IsValid() {
						r.resolveElements(pkg, argument, depth+1)
					} else {
						r.resolve(pkg, argument, depth+1)
					}
				}
			}
		}
		return
	}

	object := variableOf(info, expression)
	if object == nil {
		return
	}
	for _, source := range r.values.Sources(object) {
		switch {
		case source.Item:
			r.resolve(source.Pkg, source.Expr, depth+1) // f(a, b) into xs ...T
		case source.RangeOver:
			// A nested range: for _, row := range rows { for _, f := range row }
			r.resolveElements(source.Pkg, source.Expr, depth+2)
		default:
			r.resolveElements(source.Pkg, source.Expr, depth+1)
		}
	}
}

// variableOf returns the variable an identifier or selector names: a local
// variable, a parameter, a package variable or a field.
func variableOf(info *types.Info, expression ast.Expr) types.Object {
	switch e := expression.(type) {
	case *ast.Ident:
		if variable, ok := info.Uses[e].(*types.Var); ok {
			return variable
		}
	case *ast.SelectorExpr:
		if selection, found := info.Selections[e]; found {
			if variable, ok := selection.Obj().(*types.Var); ok {
				return variable
			}
			return nil
		}
		if variable, ok := info.Uses[e.Sel].(*types.Var); ok {
			return variable // pkg.Variable
		}
	}
	return nil
}
