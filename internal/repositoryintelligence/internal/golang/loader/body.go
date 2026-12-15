package loader

import (
	"go/ast"
)

// Body returns the statements of the function.
func (f Func) Body() *ast.BlockStmt {
	if f.Lit != nil {
		return f.Lit.Body
	}
	return f.Decl.Body
}
