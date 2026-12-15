package loader

import (
	"go/ast"
	"go/token"
	"go/types"
	"sort"
)

// Types returns every named type declared at package level in the
// project, sorted by qualified name.
func (p *Program) Types() []TypeDecl {
	var result []TypeDecl
	for _, pkg := range p.Packages {
		for _, file := range pkg.Files {
			for _, decl := range file.Syntax.Decls {
				general, ok := decl.(*ast.GenDecl)
				if !ok || general.Tok != token.TYPE {
					continue
				}
				for _, spec := range general.Specs {
					result = append(result, p.newType(pkg, file, spec.(*ast.TypeSpec)))
				}
			}
		}
	}
	sort.SliceStable(result, func(i, j int) bool {
		return result[i].QualifiedName() < result[j].QualifiedName()
	})
	return result
}

func (p *Program) newType(pkg *Package, file *File, spec *ast.TypeSpec) TypeDecl {
	_, start := p.Position(spec.Pos())
	_, end := p.Position(spec.End())
	decl := TypeDecl{
		Package:   pkg.Path,
		Name:      spec.Name.Name,
		Kind:      "other",
		Exported:  spec.Name.IsExported(),
		File:      file.Path,
		StartLine: start,
		EndLine:   end,
		Test:      file.Test,
		Generated: file.Generated,
		Helper:    pkg.Helper,
	}
	switch spec.Type.(type) {
	case *ast.StructType:
		decl.Kind = "struct"
	case *ast.InterfaceType:
		decl.Kind = "interface"
	}
	if object, ok := pkg.Info.Defs[spec.Name].(*types.TypeName); ok {
		decl.Object = object
	}
	return decl
}
