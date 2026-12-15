package endpoints

import (
	"go/ast"

	"multi_agent/internal/repositoryintelligence/internal/golang/loader"
	"multi_agent/internal/repositoryintelligence/internal/httppath"
)

// findInFunc finds the routes registered in one function.
func (f *routeFinder) findInFunc(fn loader.Func) []Endpoint {
	usesGin := importsPath(fn, ginPath)
	var endpoints []Endpoint
	var stack []ast.Node

	ast.Inspect(fn.Body(), func(node ast.Node) bool {
		if node == nil {
			stack = stack[:len(stack)-1]
			return true
		}
		stack = append(stack, node)

		call, ok := node.(*ast.CallExpr)
		if !ok {
			return true
		}
		selector, ok := call.Fun.(*ast.SelectorExpr)
		if !ok {
			return true
		}
		methods, pathArgument, handlerArgument := f.routeParts(fn.Pkg, selector.Sel.Name, call, usesGin)
		if pathArgument == nil || handlerArgument == nil {
			return true
		}
		handlers := f.handlers(handlerArgument, fn.Pkg)
		if len(handlers) == 0 {
			return true // not a route: e.g. http.Post(url, contentType, body)
		}
		if gorillaMethods := f.gorillaMethods(fn.Pkg, stack); len(gorillaMethods) > 0 {
			methods = gorillaMethods
		}

		file, line := f.graph.Program().Position(call.Pos())
		prefixes := f.prefixes(fn.Pkg, selector.X, 0)
		if len(prefixes) == 0 {
			prefixes = []string{""} // nothing known about the router: take it as the root
		}
		for _, prefix := range prefixes {
			for _, routePath := range f.values.StringsOf(fn.Pkg, pathArgument) {
				for _, method := range methods {
					method, routePath := splitPattern(method, routePath)
					for _, handler := range handlers {
						endpoints = append(endpoints, Endpoint{
							Kind:       KindHTTP,
							HTTPMethod: method,
							Path:       joinPath(prefix, routePath),
							Handler:    handler,
							File:       file,
							Line:       line,
						})
					}
				}
			}
		}
		return true
	})
	return endpoints
}

// routeParts recognizes a route registration and returns its HTTP
// methods, its path argument and its handler argument; nil when the call
// registers no route.
func (f *routeFinder) routeParts(pkg *loader.Package, name string, call *ast.CallExpr, usesGin bool) ([]string, ast.Expr, ast.Expr) {
	args := call.Args
	handlerAfter := func(index int) ast.Expr {
		if usesGin {
			return args[len(args)-1]
		}
		return args[index]
	}

	if method, ok := RouteMethods[name]; ok && len(args) >= 2 {
		return []string{method}, args[0], handlerAfter(1)
	}
	if methodFirst[name] && len(args) >= 3 {
		methods := f.values.StringsOf(pkg, args[0])
		if allHTTPMethods(methods) {
			return methods, args[1], handlerAfter(2)
		}
	}
	if pathOnly[name] && len(args) == 2 {
		return []string{httppath.AnyMethod}, args[0], args[1]
	}
	return nil, nil, nil
}

// handlers returns the project functions a handler argument stands for. A
// function literal is registered as a function of its own.
func (f *routeFinder) handlers(argument ast.Expr, pkg *loader.Package) []string {
	for {
		paren, ok := argument.(*ast.ParenExpr)
		if !ok {
			break
		}
		argument = paren.X
	}
	if literal, ok := argument.(*ast.FuncLit); ok {
		if id, ok := f.graph.Closure(literal); ok {
			return []string{id}
		}
		return nil
	}
	return f.values.FuncsOf(pkg, argument)
}

// gorillaMethods reads r.HandleFunc("/x", h).Methods("GET", "POST"): the
// route call is the receiver of a Methods call.
func (f *routeFinder) gorillaMethods(pkg *loader.Package, stack []ast.Node) []string {
	if len(stack) < 3 {
		return nil
	}
	selector, ok := stack[len(stack)-2].(*ast.SelectorExpr)
	if !ok || selector.Sel.Name != "Methods" {
		return nil
	}
	outer, ok := stack[len(stack)-3].(*ast.CallExpr)
	if !ok {
		return nil
	}
	var methods []string
	for _, argument := range outer.Args {
		methods = append(methods, f.values.StringsOf(pkg, argument)...)
	}
	return methods
}

// prefixes returns the path prefixes of a router expression. An empty
// result means nothing is known about where the router comes from, e.g. a
// parameter of a function nobody calls; "" is a root router.
func (f *routeFinder) prefixes(pkg *loader.Package, router ast.Expr, depth int) []string {
	if depth > 8 {
		return nil
	}
	switch e := router.(type) {
	case *ast.ParenExpr:
		return f.prefixes(pkg, e.X, depth)

	case *ast.CallExpr:
		if selector, ok := e.Fun.(*ast.SelectorExpr); ok {
			name := selector.Sel.Name
			if groupMethods[name] && len(e.Args) >= 1 {
				return combinePaths(orRoot(f.prefixes(pkg, selector.X, depth+1)), f.values.StringsOf(pkg, e.Args[0]))
			}
			if sameRouterMethods[name] {
				return f.prefixes(pkg, selector.X, depth+1)
			}
		}
		// A project function that returns a router.
		var result []string
		for _, id := range f.calledProjectFuncs(pkg, e) {
			for _, returned := range f.values.Returns(id) {
				result = appendOnce(result, f.prefixes(returned.Pkg, returned.Expr, depth+1)...)
			}
		}
		if len(result) > 0 {
			return result
		}
		return []string{""} // a router made by the library: gin.New(), chi.NewRouter()
	}

	// A variable, parameter or field: where its router comes from.
	object := variableObject(pkg, router)
	if object == nil {
		return nil
	}
	var result []string
	for _, m := range f.mounted[object] {
		suffixes := []string{""}
		if m.suffix != nil {
			suffixes = f.values.StringsOf(m.pkg, m.suffix)
		}
		result = appendOnce(result, combinePaths(orRoot(f.prefixes(m.pkg, m.receiver, depth+1)), suffixes)...)
	}
	if len(result) > 0 {
		// A mounted router is reached through its mount only, not as the
		// root router it was created as.
		return result
	}
	var defaults []string
	for _, source := range f.values.Sources(object) {
		if (!f.withTests && f.inTestFile(source.Expr)) || source.RangeOver || source.Item {
			continue // test routers are not part of the API
		}
		if source.Default {
			// if r == nil { r = chi.NewRouter() }: only when nothing else
			// gives the router.
			defaults = appendOnce(defaults, f.prefixes(source.Pkg, source.Expr, depth+1)...)
			continue
		}
		result = appendOnce(result, f.prefixes(source.Pkg, source.Expr, depth+1)...)
	}
	if len(result) == 0 {
		result = defaults
	}
	return result
}
