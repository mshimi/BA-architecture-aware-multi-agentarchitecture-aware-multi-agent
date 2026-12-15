package loader

import (
	"go/ast"
	"go/types"
	"strings"
)

// typeChecker checks the project packages, each one after the project
// packages it imports.
type typeChecker struct {
	program  *Program
	checking map[string]bool // to stop on import cycles
}

func (c *typeChecker) check(pkg *Package) *types.Package {
	if pkg.Types != nil {
		return pkg.Types
	}
	if c.checking[pkg.Path] {
		// An import cycle; the go command would refuse it. Go on with a
		// placeholder.
		return types.NewPackage(pkg.Path, pkg.Name)
	}
	c.checking[pkg.Path] = true

	var syntax []*ast.File
	for _, file := range pkg.Files {
		syntax = append(syntax, file.Syntax)
	}
	pkg.Info = &types.Info{
		Types:      map[ast.Expr]types.TypeAndValue{},
		Defs:       map[*ast.Ident]types.Object{},
		Uses:       map[*ast.Ident]types.Object{},
		Selections: map[*ast.SelectorExpr]*types.Selection{},
		Implicits:  map[ast.Node]types.Object{},
	}
	config := types.Config{
		Importer:    importerFunc(c.importPackage),
		Error:       func(error) { c.program.Errors++ },
		FakeImportC: true,
	}
	// Errors are counted, never returned: the result is still usable.
	pkg.Types, _ = config.Check(pkg.Path, c.program.Fset, syntax, pkg.Info)
	return pkg.Types
}

// importPackage returns a checked project package, or a placeholder for
// every other import.
func (c *typeChecker) importPackage(importPath string) (*types.Package, error) {
	if pkg, found := c.program.byPath[importPath]; found {
		return c.check(pkg), nil
	}
	placeholder := types.NewPackage(importPath, guessPackageName(importPath))
	placeholder.MarkComplete()
	return placeholder, nil
}

type importerFunc func(path string) (*types.Package, error)

func (f importerFunc) Import(path string) (*types.Package, error) { return f(path) }

// guessPackageName guesses the name of a library package from its import
// path, as the go command would see it in most projects:
// "github.com/labstack/echo/v4" -> "echo", "gopkg.in/yaml.v3" -> "yaml",
// "github.com/go-chi/chi" -> "chi".
func guessPackageName(importPath string) string {
	parts := strings.Split(importPath, "/")
	name := parts[len(parts)-1]
	if len(parts) > 1 && isMajorVersion(name) {
		name = parts[len(parts)-2]
	}
	if before, _, found := strings.Cut(name, ".v"); found {
		name = before
	}
	name = strings.TrimPrefix(name, "go-")
	name = strings.TrimSuffix(name, "-go")
	return strings.ReplaceAll(name, "-", "")
}

// isMajorVersion is true for "v2", "v5", ...
func isMajorVersion(name string) bool {
	if len(name) < 2 || name[0] != 'v' {
		return false
	}
	for _, r := range name[1:] {
		if r < '0' || r > '9' {
			return false
		}
	}
	return true
}
