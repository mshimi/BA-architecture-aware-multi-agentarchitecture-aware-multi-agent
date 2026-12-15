package flow

import (
	"go/ast"
	"go/types"

	"multi_agent/internal/repositoryintelligence/internal/golang/loader"
)

// underlyingSignature returns the function type behind a type.
func underlyingSignature(typ types.Type) (*types.Signature, bool) {
	if typ == nil {
		return nil, false
	}
	signature, ok := typ.Underlying().(*types.Signature)
	return signature, ok
}

// resolveCall finds the target of a call.
func (g *CallGraph) resolveCall(info *types.Info, asserted map[types.Object]types.Type, call *ast.CallExpr) (Call, bool) {
	fun := unwrapCallee(call.Fun)
	_, line := g.program.Position(call.Pos())

	if selector, ok := fun.(*ast.SelectorExpr); ok {
		// A method: x.Method(...).
		if selection, found := info.Selections[selector]; found {
			object, ok := selection.Obj().(*types.Func)
			if !ok || !g.isProject(object) {
				return Call{}, false
			}
			kind := CallStatic
			if declaredByInterface(object) {
				// Also through a struct that embeds an interface:
				// c.client.Do() with type Client struct { Doer }.
				kind = CallInterface
			}
			result := Call{Kind: kind, Target: objectID(object), Line: line, Node: call}
			if kind == CallInterface && object != object.Origin() {
				// A method of an instantiated generic interface.
				result.Targets = g.instantiatedImplementations(selection.Recv(), object.Name())
			}
			return result, true
		}

		// A method on a variable whose value came from a type assertion
		// on a library value: x := c.MustGet("user").(User); x.Follow().
		if receiver, ok := selector.X.(*ast.Ident); ok {
			if typ, found := asserted[info.Uses[receiver]]; found {
				object, _, _ := types.LookupFieldOrMethod(typ, true, packageOf(typ), selector.Sel.Name)
				if method, ok := object.(*types.Func); ok && g.isProject(method) {
					kind := CallStatic
					if types.IsInterface(typ) {
						kind = CallInterface
					}
					return Call{Kind: kind, Target: objectID(method), Line: line, Node: call}, true
				}
			}
		}

		// A function of another package: pkg.Function(...).
		if packageIdent, ok := selector.X.(*ast.Ident); ok {
			if name, ok := info.Uses[packageIdent].(*types.PkgName); ok {
				object, _ := info.Uses[selector.Sel].(*types.Func)
				if object != nil && g.isProject(object) {
					return Call{Kind: CallStatic, Target: objectID(object), Line: line, Node: call}, true
				}
				if _, isProjectPackage := g.program.Package(name.Imported().Path()); !isProjectPackage {
					return Call{Kind: CallLibrary, Target: name.Imported().Path() + "." + selector.Sel.Name, Line: line, Node: call}, true
				}
			}
		}
		return Call{}, false
	}

	// A function of the own package: Function(...).
	if ident, ok := fun.(*ast.Ident); ok {
		if object, ok := info.Uses[ident].(*types.Func); ok && g.isProject(object) {
			return Call{Kind: CallStatic, Target: objectID(object), Line: line, Node: call}, true
		}
	}
	return Call{}, false
}

// assertedTypes finds the variables of a function body that get their
// value from a type assertion, x := y.(T), together with T.
//
// go/types knows T, but when y has a library type (a placeholder here) it
// marks x as invalid. The assertion still says what x is.
func assertedTypes(pkg *loader.Package, body *ast.BlockStmt) map[types.Object]types.Type {
	info := pkg.Info
	result := map[types.Object]types.Type{}
	ast.Inspect(body, func(node ast.Node) bool {
		var names []ast.Expr
		var values []ast.Expr
		switch n := node.(type) {
		case *ast.AssignStmt:
			names, values = n.Lhs, n.Rhs
		case *ast.ValueSpec:
			for _, name := range n.Names {
				names = append(names, name)
			}
			values = n.Values
		default:
			return true
		}
		for i, value := range values {
			assertion, ok := value.(*ast.TypeAssertExpr)
			if !ok || assertion.Type == nil || i >= len(names) {
				continue
			}
			name, ok := names[i].(*ast.Ident)
			if !ok {
				continue
			}
			object := info.Defs[name]
			if object == nil {
				object = info.Uses[name]
			}
			if typ := typeOfSyntax(pkg, assertion.Type); object != nil && typ != nil {
				result[object] = typ
			}
		}
		return true
	})
	return result
}

// typeOfSyntax finds the project type a type expression names: T, *T or
// pkg.T. go/types does not record it when it gave up on the expression
// around it.
func typeOfSyntax(pkg *loader.Package, expression ast.Expr) types.Type {
	switch e := expression.(type) {
	case *ast.StarExpr:
		if inner := typeOfSyntax(pkg, e.X); inner != nil {
			return types.NewPointer(inner)
		}
	case *ast.Ident:
		if name, ok := pkg.Types.Scope().Lookup(e.Name).(*types.TypeName); ok {
			return name.Type()
		}
	case *ast.SelectorExpr:
		packageIdent, ok := e.X.(*ast.Ident)
		if !ok {
			return nil
		}
		if imported, ok := pkg.Info.Uses[packageIdent].(*types.PkgName); ok {
			if name, ok := imported.Imported().Scope().Lookup(e.Sel.Name).(*types.TypeName); ok {
				return name.Type()
			}
		}
	}
	return nil
}

// packageOf returns the package that declares a named type (or a pointer
// to it); it is needed to find unexported methods.
func packageOf(typ types.Type) *types.Package {
	if pointer, ok := typ.(*types.Pointer); ok {
		typ = pointer.Elem()
	}
	if named, ok := typ.(*types.Named); ok {
		return named.Obj().Pkg()
	}
	return nil
}

// declaredByInterface is true for a method declared in an interface.
func declaredByInterface(object *types.Func) bool {
	signature, ok := object.Type().(*types.Signature)
	return ok && signature.Recv() != nil && types.IsInterface(signature.Recv().Type())
}

// unwrapCallee removes parentheses and generic instantiation:
// (f)(x) and f[int](x) call f.
func unwrapCallee(expression ast.Expr) ast.Expr {
	for {
		switch e := expression.(type) {
		case *ast.ParenExpr:
			expression = e.X
		case *ast.IndexExpr:
			expression = e.X
		case *ast.IndexListExpr:
			expression = e.X
		default:
			return expression
		}
	}
}

// usedFunc returns the function an identifier or selector refers to.
func usedFunc(info *types.Info, expression ast.Expr) *types.Func {
	switch e := expression.(type) {
	case *ast.Ident:
		object, _ := info.Uses[e].(*types.Func)
		return object
	case *ast.SelectorExpr:
		if selection, found := info.Selections[e]; found {
			object, _ := selection.Obj().(*types.Func)
			return object
		}
		object, _ := info.Uses[e.Sel].(*types.Func)
		return object
	}
	return nil
}
