package testlinks

import (
	"go/ast"
	"go/types"
	"path"
	"strings"

	"multi_agent/internal/repositoryintelligence/internal/golang/flow"
)

// isMockFunc is true for a method of a real mock: a generated one
// (mockgen, mockery), one in a package named mock or mocks, or a type
// named Mock... Such methods only record and answer calls; they are never
// entered. Other doubles, in test files or helper packages like
// common/tests, are often fixtures and clients whose methods are test
// helpers (f.sendJSON, client.CancelTraining); they are walked through.
func (f *testFinder) isMockFunc(id string) bool {
	owner, _ := flow.SplitID(id)
	mock, isMock := f.mockTypes[owner]
	if !isMock || mock.Test {
		return false
	}
	last := path.Base(mock.Package)
	return mock.Generated || last == "mock" || last == "mocks" || strings.HasPrefix(mock.Name, "Mock")
}

// mockedInterfaces returns the interfaces a test replaces with a mock: the
// project interfaces implemented by the mock types its test code uses
// (&MockRepository{}, NewMockRepository(ctrl), fakeRepository{}).
func (f *testFinder) mockedInterfaces(testID string) map[string]bool {
	mocked := map[string]bool{}
	seen := map[string]bool{}
	var visit func(id string)
	visit = func(id string) {
		if seen[id] {
			return
		}
		seen[id] = true
		fn, found := f.graph.Func(id)
		if !found || fn.Body() == nil {
			return
		}
		ast.Inspect(fn.Body(), func(node ast.Node) bool {
			ident, ok := node.(*ast.Ident)
			if !ok {
				return true
			}
			for _, name := range f.mockTypesUsedBy(fn.Pkg.Info.Uses[ident]) {
				for _, iface := range f.mockInterfaces[name] {
					mocked[iface] = true
				}
			}
			return true
		})
		// Helpers in test code build mocks too.
		for _, call := range f.graph.Calls(id) {
			if target, found := f.graph.Func(call.Target); found && (target.Test || f.isMockFunc(call.Target)) {
				visit(call.Target)
			}
		}
	}
	visit(testID)
	return mocked
}

// mockTypesUsedBy returns the mock types an object names: the type itself,
// or the type a constructor function returns.
func (f *testFinder) mockTypesUsedBy(object types.Object) []string {
	var result []string
	switch o := object.(type) {
	case *types.TypeName:
		if o.Pkg() != nil {
			if _, isMock := f.mockTypes[o.Pkg().Path()+"."+o.Name()]; isMock {
				result = append(result, o.Pkg().Path()+"."+o.Name())
			}
		}
	case *types.Func:
		signature := o.Type().(*types.Signature)
		for i := 0; i < signature.Results().Len(); i++ {
			if named := flow.NamedType(signature.Results().At(i).Type()); named != nil && named.Obj().Pkg() != nil {
				name := named.Obj().Pkg().Path() + "." + named.Obj().Name()
				if _, isMock := f.mockTypes[name]; isMock {
					result = append(result, name)
				}
			}
		}
	}
	return result
}
