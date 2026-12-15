package loader

import (
	"go/ast"
	"go/types"
)

// Funcs returns every function and method declared in the project, in
// file order.
func (p *Program) Funcs() []Func {
	var funcs []Func
	for _, pkg := range p.Packages {
		for _, file := range pkg.Files {
			for _, decl := range file.Syntax.Decls {
				fn, ok := decl.(*ast.FuncDecl)
				if !ok {
					continue
				}
				funcs = append(funcs, p.newFunc(pkg, file, fn))
			}
		}
	}
	return funcs
}

func (p *Program) newFunc(pkg *Package, file *File, decl *ast.FuncDecl) Func {
	_, start := p.Position(decl.Pos())
	_, end := p.Position(decl.End())
	fn := Func{
		Package:   pkg.Path,
		Receiver:  receiverName(decl),
		Name:      decl.Name.Name,
		Params:    p.FieldsText(decl.Type.Params),
		Results:   p.FieldsText(decl.Type.Results),
		File:      file.Path,
		StartLine: start,
		EndLine:   end,
		Test:      file.Test,
		Generated: file.Generated,
		Helper:    pkg.Helper,
		Decl:      decl,
		Pkg:       pkg,
	}
	if object, ok := pkg.Info.Defs[decl.Name].(*types.Func); ok {
		fn.Object = object
	}
	return fn
}

// receiverName returns the receiver type of a method: "Service" for both
// (s Service) and (s *Service), and "List" for (l *List[T]).
func receiverName(decl *ast.FuncDecl) string {
	if decl.Recv == nil || len(decl.Recv.List) == 0 {
		return ""
	}
	expression := decl.Recv.List[0].Type
	for {
		switch e := expression.(type) {
		case *ast.StarExpr:
			expression = e.X
		case *ast.IndexExpr:
			expression = e.X
		case *ast.IndexListExpr:
			expression = e.X
		case *ast.ParenExpr:
			expression = e.X
		case *ast.Ident:
			return e.Name
		default:
			return ""
		}
	}
}
