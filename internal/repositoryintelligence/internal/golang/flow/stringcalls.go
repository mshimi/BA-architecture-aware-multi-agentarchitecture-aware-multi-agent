package flow

import (
	"go/ast"
	"go/types"
	"path"
	"strings"

	"multi_agent/internal/repositoryintelligence/internal/golang/loader"
)

// resolveCall handles the calls that build strings: fmt.Sprintf, string
// conversions and project functions that return a string.
func (r *stringResolver) resolveCall(pkg *loader.Package, call *ast.CallExpr, depth int) []string {
	info := pkg.Info
	fun := unwrapCallee(call.Fun)

	// string(x) and other conversions keep the value.
	if typeAndValue, found := info.Types[fun]; found && typeAndValue.IsType() && len(call.Args) == 1 {
		return r.resolve(pkg, call.Args[0], depth+1)
	}

	if selector, ok := fun.(*ast.SelectorExpr); ok {
		if packageIdent, ok := selector.X.(*ast.Ident); ok {
			if name, ok := info.Uses[packageIdent].(*types.PkgName); ok {
				switch name.Imported().Path() + "." + selector.Sel.Name {
				case "fmt.Sprintf":
					return r.sprintf(pkg, call, depth)
				case "path.Join":
					return r.join(pkg, call.Args, depth)
				case "net/url.Parse", "net/url.ParseRequestURI":
					if len(call.Args) == 1 {
						return r.resolve(pkg, call.Args[0], depth+1) // the URL as text
					}
				}
			}
		}

		// Methods of net/url.URL on a library value: u.String() is the URL
		// as text, base.Parse(ref) resolves ref against base.
		if _, isProject := info.Selections[selector]; !isProject {
			switch {
			case selector.Sel.Name == "String" && len(call.Args) == 0:
				return r.resolve(pkg, selector.X, depth+1)
			case (selector.Sel.Name == "Parse" || selector.Sel.Name == "ResolveReference") && len(call.Args) == 1:
				return resolveReferences(r.resolveOrUnknown(pkg, selector.X, depth+1), r.resolveOrUnknown(pkg, call.Args[0], depth+1))
			}
		}
	}

	if object := usedFunc(info, fun); object != nil && r.values.graph.isProject(object) {
		var result []string
		for _, returned := range r.values.Returns(objectID(object)) {
			result = appendValues(result, r.resolve(returned.Pkg, returned.Expr, depth+1))
		}
		return result
	}
	return nil
}

// sprintf fills the verbs of a format with the values of the arguments:
// fmt.Sprintf("/users/%s/orders", id) gives "/users/{}/orders" when id is
// unknown.
func (r *stringResolver) sprintf(pkg *loader.Package, call *ast.CallExpr, depth int) []string {
	if len(call.Args) == 0 {
		return nil
	}
	var result []string
	for _, format := range r.resolve(pkg, call.Args[0], depth+1) {
		values := []string{""}
		argument := 1
		for i := 0; i < len(format); i++ {
			if format[i] != '%' || i+1 >= len(format) {
				values = combine(values, []string{format[i : i+1]})
				continue
			}
			if format[i+1] == '%' {
				values = combine(values, []string{"%"})
				i++
				continue
			}
			// Skip flags and width up to the verb letter.
			j := i + 1
			for j < len(format) && strings.ContainsRune("+-# 0123456789.", rune(format[j])) {
				j++
			}
			filler := []string{Unknown}
			if argument < len(call.Args) {
				filler = r.resolveOrUnknown(pkg, call.Args[argument], depth+1)
			}
			argument++
			values = combine(values, filler)
			i = j
		}
		result = appendValues(result, values)
	}
	return result
}

// join builds path.Join(a, b, ...): the parts joined with slashes, then
// cleaned as path.Join does.
func (r *stringResolver) join(pkg *loader.Package, arguments []ast.Expr, depth int) []string {
	values := []string{""}
	for i, argument := range arguments {
		parts := r.resolveOrUnknown(pkg, argument, depth+1)
		if i > 0 {
			values = combine(values, []string{"/"})
		}
		values = combine(values, parts)
	}
	var result []string
	for _, value := range values {
		result = appendValues(result, []string{path.Clean(value)})
	}
	return result
}

// elements returns the string values of the elements of a slice literal.
func (r *stringResolver) elements(pkg *loader.Package, expression ast.Expr, depth int) []string {
	if literal, ok := expression.(*ast.CompositeLit); ok {
		var result []string
		for _, element := range literal.Elts {
			if pair, ok := element.(*ast.KeyValueExpr); ok {
				element = pair.Value
			}
			result = appendValues(result, r.resolve(pkg, element, depth+1))
		}
		return result
	}
	object := variableOf(pkg.Info, expression)
	if object == nil {
		return nil
	}
	var result []string
	for _, source := range r.values.Sources(object) {
		if source.Item {
			result = appendValues(result, r.resolve(source.Pkg, source.Expr, depth+1))
		} else {
			result = appendValues(result, r.elements(source.Pkg, source.Expr, depth+1))
		}
	}
	return result
}
