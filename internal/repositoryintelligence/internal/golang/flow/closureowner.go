package flow

import (
	"go/ast"
)

// ClosureOwner returns the function a function literal is written in.
func (v *Values) ClosureOwner(literal *ast.FuncLit) (string, bool) {
	owner, found := v.closures[literal]
	return owner, found
}
