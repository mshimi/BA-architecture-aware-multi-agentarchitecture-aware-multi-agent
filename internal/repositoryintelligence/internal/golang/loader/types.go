package loader

import (
	"go/ast"
	"go/token"
	"go/types"

	"multi_agent/internal/repositoryintelligence/internal/golang/gomod"
)

// Func is a function or a method of the project.
type Func struct {
	Package  string // import path
	Receiver string // the type of a method, without "*"; empty for a function
	Name     string
	Params   string // as written, e.g. "ctx context.Context, id string"
	Results  string // as written, e.g. "(*Order, error)"

	File      string
	StartLine int
	EndLine   int
	Test      bool // declared in a _test.go file
	Generated bool // declared in a generated file
	Helper    bool // declared in a package of test helpers (Package.Helper)

	Object *types.Func   // nil when the type checker could not create it
	Decl   *ast.FuncDecl // the declaration with its body; nil for a function literal
	Lit    *ast.FuncLit  // set for a function literal registered with CallGraph.Closure
	Pkg    *Package      // the package it belongs to
}

// TypeDecl is a named type of the project.
type TypeDecl struct {
	Package   string
	Name      string
	Kind      string // "struct", "interface", or "other" (e.g. type Role int)
	Exported  bool
	File      string
	StartLine int
	EndLine   int
	Test      bool
	Generated bool
	Helper    bool // declared in a package of test helpers
	Object    *types.TypeName
}

// Program is a loaded and type-checked Go project.
//
// Only the project's own packages are type-checked. Every other import
// (the standard library included) is an empty placeholder package, so
// nothing has to be downloaded or built. The project's own code gets exact
// types; expressions of library types stay unknown.
type Program struct {
	Project  gomod.Project
	Fset     *token.FileSet
	Packages []*Package // sorted by path; external test packages end in "_test"

	// Errors are the type errors found, mostly uses of library types. They
	// never stop the analysis.
	Errors int

	byPath map[string]*Package
}

// Package is one Go package, together with its test files. Tests in the
// same package are checked with it; an external test package (package
// x_test) is a Package of its own with the path "x_test".
type Package struct {
	Path  string // import path
	Name  string
	Dir   string // relative to the project root, with forward slashes
	Files []*File
	Types *types.Package
	Info  *types.Info

	// Helper is true for a package of test helpers outside the test files:
	// its production files import a testing package (testing, httptest,
	// testify), or its name says so (see IsTestHelperPackage).
	Helper bool
}

// File is one parsed file of a package.
type File struct {
	Path      string // relative to the project root, with forward slashes
	Syntax    *ast.File
	Test      bool // a _test.go file
	Generated bool // marked "Code generated ... DO NOT EDIT."
}
