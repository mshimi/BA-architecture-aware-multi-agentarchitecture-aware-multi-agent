package flow

import (
	"go/ast"
	"go/constant"
	"go/token"
	"go/types"

	"multi_agent/internal/repositoryintelligence/internal/golang/loader"
)

// Unknown stands for a part of a string that cannot be known without
// running the program, e.g. "/users/" + id gives "/users/{}".
const Unknown = "{}"

// maxStringValues limits how many values one expression can have; table
// driven tests can list many.
const maxStringValues = 50

// libraryConstants are string constants of the standard library that the
// placeholder packages do not know.
var libraryConstants = map[string]string{
	"net/http.MethodGet":     "GET",
	"net/http.MethodHead":    "HEAD",
	"net/http.MethodPost":    "POST",
	"net/http.MethodPut":     "PUT",
	"net/http.MethodPatch":   "PATCH",
	"net/http.MethodDelete":  "DELETE",
	"net/http.MethodConnect": "CONNECT",
	"net/http.MethodOptions": "OPTIONS",
	"net/http.MethodTrace":   "TRACE",
}

// StringsOf returns the values a string expression can have. Parts that
// cannot be known are Unknown; the result is never empty.
func (v *Values) StringsOf(pkg *loader.Package, expression ast.Expr) []string {
	return v.StringsIn(pkg, expression, nil)
}

type stringResolver struct {
	values   *Values
	seen     map[types.Object]bool
	partial  map[types.Object][]string // values of a variable found so far, for x = "." + x
	bindings Bindings                  // of the call the current expression is written in
}

func (r *stringResolver) resolve(pkg *loader.Package, expression ast.Expr, depth int) []string {
	if expression == nil || depth > maxFlowDepth {
		return nil
	}
	info := pkg.Info

	// A constant, also one built from other constants: "/api" + Version.
	if typeAndValue, found := info.Types[expression]; found && typeAndValue.Value != nil {
		return []string{constantText(typeAndValue.Value)}
	}

	switch e := expression.(type) {
	case *ast.ParenExpr:
		return r.resolve(pkg, e.X, depth)

	case *ast.BasicLit:
		value := constant.MakeFromLiteral(e.Value, e.Kind, 0)
		if value.Kind() == constant.Unknown {
			return nil
		}
		return []string{constantText(value)}

	case *ast.BinaryExpr:
		if e.Op != token.ADD {
			return nil
		}
		return combine(r.resolveOrUnknown(pkg, e.X, depth+1), r.resolveOrUnknown(pkg, e.Y, depth+1))

	case *ast.CallExpr:
		return r.resolveCall(pkg, e, depth)

	case *ast.SelectorExpr:
		// A constant of the standard library: http.MethodGet.
		if packageIdent, ok := e.X.(*ast.Ident); ok {
			if name, ok := info.Uses[packageIdent].(*types.PkgName); ok {
				if value, known := libraryConstants[name.Imported().Path()+"."+e.Sel.Name]; known {
					return []string{value}
				}
			}
		}
		// A field of a struct value: tc.URL. The struct literals that flow
		// into tc on this path say what the field holds; only without them
		// every value ever given to the field counts.
		if selection, found := info.Selections[e]; found && selection.Kind() == types.FieldVal {
			if values, found := r.fieldOfLiterals(pkg, e.X, selection.Obj(), depth+1); found {
				return values
			}
		}
	}

	// A variable, parameter or field: follow what flows into it.
	object := variableOf(info, expression)
	if object == nil {
		return nil
	}
	if r.seen[object] {
		// The variable refers to itself, as in path = "." + path: it
		// stands for the values its other sources give.
		return r.partial[object]
	}
	r.seen[object] = true
	defer delete(r.seen, object) // the same variable may come back on another path
	defer delete(r.partial, object)

	sources, bound := r.bindings[object]
	if !bound {
		sources = r.values.Sources(object)
	}
	// Sources that do not refer to the variable first, so a source that
	// does (x = "." + x) builds on their values.
	sources = selfLast(sources, object)
	var result []string
	for _, source := range sources {
		r.partial[object] = result
		outer := r.bindings
		if bound {
			r.bindings = source.Bindings // the argument is written in the caller
		}
		if source.RangeOver {
			result = appendValues(result, r.elements(source.Pkg, source.Expr, depth+1))
		} else {
			result = appendValues(result, r.resolve(source.Pkg, source.Expr, depth+1))
		}
		r.bindings = outer
	}
	return result
}

// resolveOrUnknown is resolve, with Unknown when nothing is known.
func (r *stringResolver) resolveOrUnknown(pkg *loader.Package, expression ast.Expr, depth int) []string {
	if values := r.resolve(pkg, expression, depth); len(values) > 0 {
		return values
	}
	return []string{Unknown}
}

// combine joins every left value with every right value.
func combine(left, right []string) []string {
	var result []string
	for _, l := range left {
		for _, r := range right {
			result = appendValues(result, []string{l + r})
		}
	}
	return result
}

// appendValues adds values that are not in the list yet, up to the limit.
func appendValues(list []string, values []string) []string {
	for _, value := range values {
		if len(list) >= maxStringValues {
			break
		}
		list = appendOnce(list, value)
	}
	return list
}
