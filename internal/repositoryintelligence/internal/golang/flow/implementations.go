package flow

import (
	"go/types"

	"multi_agent/internal/repositoryintelligence/internal/golang/loader"
)

// Implementations returns the methods that implement an interface method.
func (g *CallGraph) Implementations(interfaceMethod string) []string {
	return g.implementations[interfaceMethod]
}

// findImplementations pairs every method of a project interface with the
// project types that implement it. Mocks are left out: a mock stands in for
// the real code in tests, it is not a way the program runs.
func (g *CallGraph) findImplementations() {
	var concrete []loader.TypeDecl
	var interfaces []loader.TypeDecl
	for _, typ := range g.program.Types() {
		if typ.Object == nil {
			continue
		}
		if typ.Kind == "interface" {
			interfaces = append(interfaces, typ)
		} else if !loader.IsMock(typ) {
			concrete = append(concrete, typ)
		}
	}
	g.concrete = concrete

	for _, iface := range interfaces {
		underlying, ok := iface.Object.Type().Underlying().(*types.Interface)
		if !ok {
			continue
		}
		for i := 0; i < underlying.NumMethods(); i++ {
			method := underlying.Method(i)
			// The key is the method as calls name it: an embedded
			// interface's method keeps the name of the embedded interface.
			key := objectID(method)
			if key == "" {
				continue
			}
			g.implementations[key] = nil // known interface method, maybe without implementation

			for _, typ := range concrete {
				if !Implements(typ.Object.Type(), underlying) {
					continue
				}
				object, _, _ := types.LookupFieldOrMethod(typ.Object.Type(), true, typ.Object.Pkg(), method.Name())
				if found, ok := object.(*types.Func); ok && g.isProject(found) && !declaredByInterface(found) {
					g.implementations[key] = appendOnce(g.implementations[key], objectID(found))
				}
			}
		}
	}
}
