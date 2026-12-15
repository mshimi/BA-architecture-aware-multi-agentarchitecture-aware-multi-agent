package loader

import (
	"go/ast"
	"go/parser"
	"path"
	"path/filepath"
	"strings"

	"multi_agent/internal/repositoryintelligence/internal/golang/gomod"
)

// parse reads every file that the build uses and groups it into packages.
func (p *Program) parse(files []string) error {
	for _, name := range files {
		if !fileNameMatches(name) {
			continue
		}
		syntax, err := parser.ParseFile(p.Fset, filepath.Join(p.Project.Root, filepath.FromSlash(name)), nil, parser.ParseComments|parser.SkipObjectResolution)
		if err != nil {
			// A file that does not parse is left out, like a broken file
			// in a Java project; the rest of the project is still read.
			p.Errors++
			continue
		}
		if !buildConstraintsMatch(syntax) || isViewTemplate(name, syntax) {
			continue
		}

		dir := path.Dir(name)
		mod, found := p.Project.ModOf(dir)
		if !found {
			continue
		}
		importPath := importPathOf(mod, dir)

		packageName := syntax.Name.Name
		if strings.HasSuffix(packageName, "_test") && strings.HasSuffix(name, "_test.go") {
			importPath += "_test" // external test package
		}

		pkg := p.byPath[importPath]
		if pkg == nil {
			pkg = &Package{Path: importPath, Name: strings.TrimSuffix(packageName, "_test"), Dir: dir}
			if strings.HasSuffix(importPath, "_test") {
				pkg.Name = packageName
			}
			p.byPath[importPath] = pkg
		}
		if packageName != pkg.Name && !strings.HasSuffix(name, "_test.go") {
			// A second package name in one folder (e.g. a generator
			// script): not part of the build.
			continue
		}
		pkg.Files = append(pkg.Files, &File{
			Path:      name,
			Syntax:    syntax,
			Test:      strings.HasSuffix(name, "_test.go"),
			Generated: ast.IsGenerated(syntax),
		})
	}
	return nil
}

// isViewTemplate is true for Go code generated from HTML view templates
// (templ, ego, quicktemplate). The analysis covers the backend only, so
// the view layer is left out like HTML and JavaScript files are.
func isViewTemplate(name string, syntax *ast.File) bool {
	if strings.HasSuffix(name, "_templ.go") || strings.HasSuffix(name, ".ego.go") || strings.HasSuffix(name, ".qtpl.go") {
		return true
	}
	if !ast.IsGenerated(syntax) || len(syntax.Comments) == 0 {
		return false
	}
	header := strings.ToLower(syntax.Comments[0].Text())
	return strings.Contains(header, "by templ") || strings.Contains(header, "by ego") || strings.Contains(header, "by qtc")
}

// importPathOf returns the import path of a folder in a module:
// module "github.com/shop/api" + folder "order/web" -> "github.com/shop/api/order/web".
func importPathOf(mod gomod.Mod, dir string) string {
	relative := dir
	if mod.Dir != "." {
		relative = strings.TrimPrefix(strings.TrimPrefix(dir, mod.Dir), "/")
	}
	if relative == "" || relative == "." {
		return mod.Path
	}
	return mod.Path + "/" + relative
}
