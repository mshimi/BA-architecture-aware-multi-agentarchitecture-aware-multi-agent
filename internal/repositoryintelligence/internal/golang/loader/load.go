package loader

import (
	"go/token"
	"sort"
	"strings"

	"multi_agent/internal/repositoryintelligence/internal/golang/gomod"
)

// Load parses and type-checks the project's packages.
func Load(project gomod.Project) (*Program, error) {
	program := &Program{
		Project: project,
		Fset:    token.NewFileSet(),
		byPath:  map[string]*Package{},
	}

	var files []string
	files = append(files, project.SourceFiles...)
	files = append(files, project.TestFiles...)
	if err := program.parse(files); err != nil {
		return nil, err
	}

	for _, pkg := range program.byPath {
		program.Packages = append(program.Packages, pkg)
	}
	sort.Slice(program.Packages, func(i, j int) bool {
		return program.Packages[i].Path < program.Packages[j].Path
	})

	for _, pkg := range program.Packages {
		pkg.Helper = IsTestHelperPackage(pkg.Path) || importsTesting(pkg)
	}

	checker := typeChecker{program: program, checking: map[string]bool{}}
	for _, pkg := range program.Packages {
		checker.check(pkg)
	}
	return program, nil
}

// testingImports are packages only test code imports.
var testingImports = map[string]bool{
	"testing":                             true,
	"net/http/httptest":                   true,
	"github.com/stretchr/testify/assert":  true,
	"github.com/stretchr/testify/require": true,
	"github.com/stretchr/testify/mock":    true,
	"github.com/golang/mock/gomock":       true,
	"go.uber.org/mock/gomock":             true,
}

// importsTesting is true when a hand-written production file of the
// package imports a testing package: real production code never does.
// Generated files do not count: mockgen writes its mocks next to the real
// code, and they import gomock.
func importsTesting(pkg *Package) bool {
	for _, file := range pkg.Files {
		if file.Test || file.Generated {
			continue
		}
		for _, spec := range file.Syntax.Imports {
			if testingImports[strings.Trim(spec.Path.Value, `"`)] {
				return true
			}
		}
	}
	return false
}
