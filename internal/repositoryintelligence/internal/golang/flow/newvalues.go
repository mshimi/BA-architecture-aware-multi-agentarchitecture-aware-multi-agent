package flow

import (
	"go/ast"
	"go/token"
	"go/types"

	"multi_agent/internal/repositoryintelligence/internal/golang/loader"
)

// NewValues builds the index for a call graph.
func NewValues(graph *CallGraph) *Values {
	v := &Values{
		graph:    graph,
		sources:  map[types.Object][]Source{},
		returns:  map[string][]Source{},
		closures: map[*ast.FuncLit]string{},
	}
	for _, pkg := range graph.program.Packages {
		if pkg.Info == nil {
			continue
		}
		for _, file := range pkg.Files {
			// Package level declarations: var handler = ...
			for _, decl := range file.Syntax.Decls {
				if general, ok := decl.(*ast.GenDecl); ok {
					v.indexNode(pkg, "", general)
				}
			}
		}
	}
	for _, id := range graph.ids {
		fn := graph.funcs[id]
		if fn.Body() != nil && fn.Pkg.Info != nil {
			v.indexNode(fn.Pkg, id, fn.Body())
		}
	}
	return v
}

// indexDynamicCalls flows the arguments of calls through function values
// (callback(router), s.handler(c)) into the parameters of every function
// that can be called there. It runs after the main index, because finding
// those functions needs the flows of the main index.
func (v *Values) indexDynamicCalls() {
	for _, id := range v.graph.ids {
		fn := v.graph.funcs[id]
		if fn.Body() == nil || fn.Pkg.Info == nil {
			continue
		}
		ast.Inspect(fn.Body(), func(node ast.Node) bool {
			call, ok := node.(*ast.CallExpr)
			if !ok {
				return true
			}
			fun := unwrapCallee(call.Fun)
			if variableOf(fn.Pkg.Info, fun) == nil {
				return true
			}
			if _, isSignature := underlyingSignature(fn.Pkg.Info.TypeOf(fun)); !isSignature {
				return true
			}
			for _, target := range v.FuncsOf(fn.Pkg, fun) {
				v.addArgumentsTo(fn.Pkg, target, call)
			}
			return true
		})
	}
}

func (v *Values) add(object types.Object, source Source) {
	if object == nil || source.Expr == nil {
		return
	}
	v.sources[object] = append(v.sources[object], source)
}

// indexNode records every flow written below a node. owner is the FuncID
// of the function the node belongs to; empty at package level.
func (v *Values) indexNode(pkg *loader.Package, owner string, node ast.Node) {
	info := pkg.Info
	defaults := map[*ast.AssignStmt]bool{} // assignments under "if x == nil"
	ast.Inspect(node, func(n ast.Node) bool {
		switch n := n.(type) {
		case *ast.FuncLit:
			if owner != "" {
				v.closures[n] = owner
			}

		case *ast.IfStmt:
			for _, assignment := range nilDefaults(info, n) {
				defaults[assignment] = true
			}

		case *ast.AssignStmt:
			if n.Tok != token.ASSIGN && n.Tok != token.DEFINE {
				break // x += y keeps x and adds to it; not a new value
			}
			if len(n.Lhs) == len(n.Rhs) {
				for i := range n.Lhs {
					v.add(v.target(info, n.Lhs[i]), Source{Expr: n.Rhs[i], Pkg: pkg, Default: defaults[n]})
				}
			} else if len(n.Rhs) == 1 {
				// u, err := url.Parse(s): the first result, as Returns keeps it.
				v.add(v.target(info, n.Lhs[0]), Source{Expr: n.Rhs[0], Pkg: pkg})
			}

		case *ast.ValueSpec:
			if len(n.Names) == len(n.Values) {
				for i, name := range n.Names {
					v.add(info.Defs[name], Source{Expr: n.Values[i], Pkg: pkg})
				}
			} else if len(n.Values) == 1 && len(n.Names) > 0 {
				v.add(info.Defs[n.Names[0]], Source{Expr: n.Values[0], Pkg: pkg})
			}

		case *ast.RangeStmt:
			if n.Value != nil {
				v.add(v.target(info, n.Value), Source{Expr: n.X, Pkg: pkg, RangeOver: true})
			}

		case *ast.CompositeLit:
			v.indexStructLiteral(pkg, n)

		case *ast.ReturnStmt:
			if owner != "" && len(n.Results) > 0 && !v.insideClosure(node, n) {
				v.returns[owner] = append(v.returns[owner], Source{Expr: n.Results[0], Pkg: pkg})
			}

		case *ast.CallExpr:
			v.indexCall(pkg, n)
		}
		return true
	})
}

// nilDefaults returns the assignments of "if x == nil { x = ... }" that
// give x its default.
func nilDefaults(info *types.Info, statement *ast.IfStmt) []*ast.AssignStmt {
	condition, ok := statement.Cond.(*ast.BinaryExpr)
	if !ok || condition.Op != token.EQL {
		return nil
	}
	if ident, ok := condition.Y.(*ast.Ident); !ok || ident.Name != "nil" {
		return nil
	}
	checked := variableOf(info, condition.X)
	if checked == nil {
		return nil
	}
	var result []*ast.AssignStmt
	for _, inner := range statement.Body.List {
		assignment, ok := inner.(*ast.AssignStmt)
		if ok && len(assignment.Lhs) == 1 && variableOf(info, assignment.Lhs[0]) == checked {
			result = append(result, assignment)
		}
	}
	return result
}

// insideClosure is true when a return statement belongs to a function
// literal inside the body, not to the function itself.
func (v *Values) insideClosure(body ast.Node, statement *ast.ReturnStmt) bool {
	inside := false
	ast.Inspect(body, func(n ast.Node) bool {
		literal, ok := n.(*ast.FuncLit)
		if !ok {
			return !inside
		}
		if literal.Pos() <= statement.Pos() && statement.End() <= literal.End() {
			inside = true
		}
		return false // do not look into nested literals again
	})
	return inside
}

// target returns the variable an assignment writes: x, or the field in s.f.
func (v *Values) target(info *types.Info, expression ast.Expr) types.Object {
	switch e := expression.(type) {
	case *ast.Ident:
		if object := info.Defs[e]; object != nil {
			return object
		}
		return info.Uses[e]
	case *ast.SelectorExpr:
		if selection, found := info.Selections[e]; found {
			return selection.Obj()
		}
	case *ast.StarExpr:
		return v.target(info, e.X)
	}
	return nil
}
