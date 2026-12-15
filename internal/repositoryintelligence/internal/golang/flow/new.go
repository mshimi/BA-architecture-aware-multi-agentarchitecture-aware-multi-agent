package flow

import (
	"go/ast"
	"go/types"
	"sort"

	"multi_agent/internal/repositoryintelligence/internal/golang/loader"
)

// New indexes every function of the program, tests included.
func New(program *loader.Program) *CallGraph {
	g := &CallGraph{
		program:         program,
		funcs:           map[string]loader.Func{},
		calls:           map[string][]Call{},
		implementations: map[string][]string{},
	}
	for _, fn := range program.Funcs() {
		id := FuncID(fn)
		if earlier, seen := g.funcs[id]; seen {
			// Several functions with one ID, e.g. several init functions:
			// the first by file and line stands for all, whatever the
			// order of the files.
			if comesFirst(fn, earlier) {
				g.funcs[id] = fn
			}
			continue
		}
		g.funcs[id] = fn
		g.ids = append(g.ids, id)
	}
	sort.Strings(g.ids)

	// Implementations and value flows are needed to resolve calls through
	// interfaces and through function-typed variables.
	g.findImplementations()
	g.values = NewValues(g)
	g.values.indexDynamicCalls()
	for _, id := range g.ids {
		g.calls[id] = g.collectCalls(id, g.funcs[id])
	}
	return g
}

// collectCalls walks a function body, closures included. A project
// function that is named but not called (h.List in r.GET("/", h.List)) is
// a CallValue.
func (g *CallGraph) collectCalls(id string, fn loader.Func) []Call {
	body := fn.Body()
	if body == nil || fn.Pkg.Info == nil {
		return nil
	}
	info := fn.Pkg.Info
	asserted := assertedTypes(fn.Pkg, body)
	var calls []Call
	handled := map[ast.Node]bool{} // names already seen as part of a call or selector

	ast.Inspect(body, func(node ast.Node) bool {
		switch n := node.(type) {
		case *ast.CallExpr:
			fun := unwrapCallee(n.Fun)
			handled[fun] = true
			if selector, ok := fun.(*ast.SelectorExpr); ok {
				handled[selector.Sel] = true
			}
			if call, ok := g.resolveCall(info, asserted, n); ok {
				calls = append(calls, call)
			} else {
				calls = append(calls, g.dynamicCalls(id, fn.Pkg, n)...)
			}
		case *ast.SelectorExpr:
			handled[n.Sel] = true
			if !handled[n] {
				calls = g.appendValue(calls, info, n)
			}
		case *ast.Ident:
			if !handled[n] {
				calls = g.appendValue(calls, info, n)
			}
		}
		return true
	})
	return calls
}

// dynamicCalls resolves a call of a function-typed variable, parameter or
// field (f(x), s.handler(x)) to the project functions that can flow into
// it. A closure written in the same function is not a call of its own: its
// calls already belong to the function.
func (g *CallGraph) dynamicCalls(id string, pkg *loader.Package, call *ast.CallExpr) []Call {
	fun := unwrapCallee(call.Fun)
	if variableOf(pkg.Info, fun) == nil {
		if _, isCall := fun.(*ast.CallExpr); !isCall {
			return nil // a conversion, a builtin or a library function
		}
	}
	if _, isSignature := underlyingSignature(pkg.Info.TypeOf(fun)); !isSignature {
		return nil
	}
	_, line := g.program.Position(call.Pos())
	var calls []Call
	for _, target := range g.values.FuncsOf(pkg, fun) {
		if target == id || g.isOwnClosure(id, target) {
			continue // its calls are already part of this function
		}
		calls = append(calls, Call{Kind: CallDynamic, Target: target, Line: line, Node: call})
	}
	return calls
}

// isOwnClosure is true when target is a function literal written inside
// the function id.
func (g *CallGraph) isOwnClosure(id, target string) bool {
	fn, found := g.funcs[target]
	if !found || fn.Lit == nil {
		return false
	}
	owner, _ := g.values.ClosureOwner(fn.Lit)
	return owner == id
}

// appendValue adds a CallValue when the expression names a project function.
func (g *CallGraph) appendValue(calls []Call, info *types.Info, expression ast.Expr) []Call {
	object := usedFunc(info, expression)
	if object == nil || !g.isProject(object) {
		return calls
	}
	_, line := g.program.Position(expression.Pos())
	return append(calls, Call{Kind: CallValue, Target: objectID(object), Line: line})
}

func appendOnce(list []string, value string) []string {
	for _, existing := range list {
		if existing == value {
			return list
		}
	}
	return append(list, value)
}

// comesFirst is true when a is written before b: in an earlier file by
// name, or earlier in the same file.
func comesFirst(a, b loader.Func) bool {
	if a.File != b.File {
		return a.File < b.File
	}
	return a.StartLine < b.StartLine
}
