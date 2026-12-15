package flow

import (
	"go/ast"
	"go/constant"
	"go/types"

	"multi_agent/internal/repositoryintelligence/internal/golang/loader"
)

// fieldOfLiterals finds the struct literals that flow into a struct
// expression and returns the values they give the field. found is false
// when no literal is known.
func (r *stringResolver) fieldOfLiterals(pkg *loader.Package, expression ast.Expr, field types.Object, depth int) ([]string, bool) {
	var result []string
	found := false
	r.eachLiteral(pkg, expression, depth, false, func(literalPkg *loader.Package, literal *ast.CompositeLit) {
		value := fieldValue(literalPkg, literal, field)
		if value == nil {
			return
		}
		found = true
		result = appendValues(result, r.resolveOrUnknown(literalPkg, value, depth+1))
	})
	return result, found
}

// eachLiteral calls visit for every composite literal that can flow into
// an expression (element: into one element of it), following variables,
// table rows ("for _, tc := range tests") and bound parameters.
func (r *stringResolver) eachLiteral(pkg *loader.Package, expression ast.Expr, depth int, element bool, visit func(*loader.Package, *ast.CompositeLit)) {
	if expression == nil || depth > maxFlowDepth {
		return
	}
	switch e := expression.(type) {
	case *ast.ParenExpr:
		r.eachLiteral(pkg, e.X, depth, element, visit)
		return
	case *ast.UnaryExpr:
		r.eachLiteral(pkg, e.X, depth, element, visit) // &T{...}
		return
	case *ast.CompositeLit:
		if !element {
			visit(pkg, e)
			return
		}
		for _, item := range e.Elts {
			if pair, ok := item.(*ast.KeyValueExpr); ok {
				item = pair.Value
			}
			r.eachLiteral(pkg, item, depth+1, false, visit)
		}
		return
	}

	object := variableOf(pkg.Info, expression)
	if object == nil || r.seen[object] {
		return
	}
	r.seen[object] = true
	defer delete(r.seen, object)

	sources, bound := r.bindings[object]
	if !bound {
		sources = r.values.Sources(object)
	}
	for _, source := range sources {
		outer := r.bindings
		if bound {
			r.bindings = source.Bindings
		}
		switch {
		case source.RangeOver:
			r.eachLiteral(source.Pkg, source.Expr, depth+1, true, visit)
		case source.Item && element:
			r.eachLiteral(source.Pkg, source.Expr, depth+1, false, visit)
		default:
			r.eachLiteral(source.Pkg, source.Expr, depth+1, element, visit)
		}
		r.bindings = outer
	}
}

// fieldValue returns the expression a struct literal gives a field: by
// key (T{URL: "/x"}) or by position (T{"GET", "/x"}).
func fieldValue(pkg *loader.Package, literal *ast.CompositeLit, field types.Object) ast.Expr {
	typ := pkg.Info.TypeOf(literal)
	if typ == nil {
		return nil
	}
	if pointer, ok := typ.(*types.Pointer); ok {
		typ = pointer.Elem()
	}
	structType, ok := typ.Underlying().(*types.Struct)
	if !ok {
		return nil
	}
	for i, element := range literal.Elts {
		if pair, ok := element.(*ast.KeyValueExpr); ok {
			if key, ok := pair.Key.(*ast.Ident); ok && pkg.Info.Uses[key] == field {
				return pair.Value
			}
			continue
		}
		if i < structType.NumFields() && structType.Field(i) == field {
			return element
		}
	}
	return nil
}

// constantText is a constant as it appears in a string: the text of a
// string constant, the digits of a number.
func constantText(value constant.Value) string {
	if value.Kind() == constant.String {
		return constant.StringVal(value)
	}
	return value.ExactString()
}
