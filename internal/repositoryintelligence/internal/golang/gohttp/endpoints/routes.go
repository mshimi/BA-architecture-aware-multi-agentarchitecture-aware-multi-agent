package endpoints

import (
	"go/ast"
	"go/types"
	"strings"

	"multi_agent/internal/repositoryintelligence/internal/golang/flow"
	"multi_agent/internal/repositoryintelligence/internal/golang/loader"
)

// routeFinder finds the HTTP routes of a program.
type routeFinder struct {
	graph  *flow.CallGraph
	values *flow.Values

	// withTests also reads the routes that tests register on their own
	// routers, e.g. UsersRegister(r.Group("/users")) without the /api of
	// the real server.
	withTests bool

	// mounted holds prefixes that come from the router a variable is
	// given to: chi r.Route("/x", func(r chi.Router) {...}) and
	// r.Mount("/x", sub).
	mounted map[types.Object][]mount
}

type mount struct {
	pkg      *loader.Package
	receiver ast.Expr // the router the variable is mounted on
	suffix   ast.Expr // the path added; nil for none
}

// Routes returns the HTTP routes registered in the production code,
// or, withTests, also the routes tests register.
func Routes(graph *flow.CallGraph, withTests bool) []Endpoint {
	finder := routeFinder{graph: graph, values: graph.Values(), withTests: withTests, mounted: map[types.Object][]mount{}}
	productionFuncs := finder.productionFuncs()

	for _, fn := range productionFuncs {
		finder.findMounts(fn)
	}
	var endpoints []Endpoint
	for _, fn := range productionFuncs {
		endpoints = append(endpoints, finder.findInFunc(fn)...)
	}
	return endpoints
}

func (f *routeFinder) productionFuncs() []loader.Func {
	var result []loader.Func
	for _, id := range f.graph.IDs() {
		fn, _ := f.graph.Func(id)
		if (f.withTests || !fn.Test) && fn.Body() != nil && fn.Pkg.Info != nil {
			result = append(result, fn)
		}
	}
	return result
}

// findMounts records the routers that get their prefix from another
// router: chi Route and Group take a function with a router parameter,
// chi Mount takes a sub router.
func (f *routeFinder) findMounts(fn loader.Func) {
	ast.Inspect(fn.Body(), func(node ast.Node) bool {
		call, ok := node.(*ast.CallExpr)
		if !ok {
			return true
		}
		selector, ok := call.Fun.(*ast.SelectorExpr)
		if !ok {
			return true
		}
		switch {
		case selector.Sel.Name == "Route" && len(call.Args) == 2:
			f.mountLiteral(fn.Pkg, call.Args[1], mount{pkg: fn.Pkg, receiver: selector.X, suffix: call.Args[0]})
		case selector.Sel.Name == "Group" && len(call.Args) == 1:
			f.mountLiteral(fn.Pkg, call.Args[0], mount{pkg: fn.Pkg, receiver: selector.X})
		case selector.Sel.Name == "Mount" && len(call.Args) == 2:
			for _, object := range f.routerVariables(fn.Pkg, call.Args[1], 0) {
				f.mounted[object] = append(f.mounted[object], mount{pkg: fn.Pkg, receiver: selector.X, suffix: call.Args[0]})
			}
		}
		return true
	})
}

// mountLiteral gives the router parameter of func(r chi.Router) {...} the
// prefix of the router it is called on.
func (f *routeFinder) mountLiteral(pkg *loader.Package, argument ast.Expr, m mount) {
	literal, ok := argument.(*ast.FuncLit)
	if !ok || literal.Type.Params == nil || len(literal.Type.Params.List) == 0 {
		return
	}
	names := literal.Type.Params.List[0].Names
	if len(names) == 0 {
		return
	}
	if object := pkg.Info.Defs[names[0]]; object != nil {
		f.mounted[object] = append(f.mounted[object], m)
	}
}

// routerVariables returns the variables that hold the router an
// expression gives: sub, or the local router a function like newUserRouter()
// returns.
func (f *routeFinder) routerVariables(pkg *loader.Package, expression ast.Expr, depth int) []types.Object {
	if depth > 4 {
		return nil
	}
	if ident, ok := expression.(*ast.Ident); ok {
		if object := pkg.Info.Uses[ident]; object != nil {
			return []types.Object{object}
		}
	}
	call, ok := expression.(*ast.CallExpr)
	if !ok {
		return nil
	}
	var result []types.Object
	for _, id := range f.calledProjectFuncs(pkg, call) {
		for _, returned := range f.values.Returns(id) {
			result = append(result, f.routerVariables(returned.Pkg, returned.Expr, depth+1)...)
		}
	}
	// A handler built from a router: Mount("/api", createHandler(apiRouter))
	// or Mount("/api", cors(router)) serves the routes of that router.
	for _, argument := range call.Args {
		if ident, ok := argument.(*ast.Ident); ok {
			if object := pkg.Info.Uses[ident]; object != nil {
				result = append(result, object)
			}
		}
	}
	return result
}

// calledProjectFuncs returns the project functions a call can reach.
func (f *routeFinder) calledProjectFuncs(pkg *loader.Package, call *ast.CallExpr) []string {
	var fun ast.Expr = call.Fun
	if ident, ok := fun.(*ast.Ident); ok {
		if object, ok := pkg.Info.Uses[ident].(*types.Func); ok {
			return f.projectID(object)
		}
	}
	if selector, ok := fun.(*ast.SelectorExpr); ok {
		if selection, found := pkg.Info.Selections[selector]; found {
			if object, ok := selection.Obj().(*types.Func); ok {
				return f.projectID(object)
			}
		}
		if object, ok := pkg.Info.Uses[selector.Sel].(*types.Func); ok {
			return f.projectID(object)
		}
	}
	return nil
}

func (f *routeFinder) projectID(object *types.Func) []string {
	if !f.graph.IsProject(object) {
		return nil
	}
	return []string{flow.ObjectID(object)}
}

func (f *routeFinder) inTestFile(expression ast.Expr) bool {
	file, _ := f.graph.Program().Position(expression.Pos())
	return strings.HasSuffix(file, "_test.go")
}
