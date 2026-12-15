package flow

import (
	"go/ast"
	"strconv"
)

// Closure registers a function literal as a function of its own, so it can
// be traced: a handler written as func(c *gin.Context) {...}. It is named
// like Go names closures, after the function it is written in and its
// place there: "pkg.main.func1". The calls inside the literal still belong
// to that function as well.
func (g *CallGraph) Closure(literal *ast.FuncLit) (string, bool) {
	ownerID, found := g.values.ClosureOwner(literal)
	if !found {
		return "", false
	}
	owner := g.funcs[ownerID]

	number := 0
	ast.Inspect(owner.Body(), func(node ast.Node) bool {
		if lit, ok := node.(*ast.FuncLit); ok && number >= 0 {
			number++
			if lit == literal {
				number = -number // found: stop counting
			}
		}
		return true
	})
	if number >= 0 {
		return "", false
	}

	fn := owner
	fn.Name = owner.Name + ".func" + strconv.Itoa(-number)
	fn.Lit = literal
	fn.Decl = nil
	fn.Object = nil
	_, fn.StartLine = g.program.Position(literal.Pos())
	_, fn.EndLine = g.program.Position(literal.End())
	fn.Params = g.program.FieldsText(literal.Type.Params)
	fn.Results = g.program.FieldsText(literal.Type.Results)

	id := FuncID(fn)
	if _, exists := g.funcs[id]; !exists {
		g.funcs[id] = fn // first, so a closure that refers to itself ends
		g.calls[id] = g.collectCalls(id, fn)
	}
	return id, true
}
