package flow

import (
	"go/types"
)

// ImplementationsOf returns the functions an interface call reaches: the
// implementations for the call's type arguments when the interface is
// generic, otherwise every implementation of the interface method.
func (g *CallGraph) ImplementationsOf(call Call) []string {
	if len(call.Targets) > 0 {
		return call.Targets
	}
	return g.implementations[call.Target]
}

// instantiatedImplementations returns the project methods that implement
// an instantiated interface (CommandHandler[CancelTraining]).
func (g *CallGraph) instantiatedImplementations(receiver types.Type, method string) []string {
	iface, ok := receiver.Underlying().(*types.Interface)
	if !ok {
		return nil
	}
	var result []string
	for _, typ := range g.concrete {
		if !Implements(typ.Object.Type(), iface) {
			continue
		}
		object, _, _ := types.LookupFieldOrMethod(typ.Object.Type(), true, typ.Object.Pkg(), method)
		if found, ok := object.(*types.Func); ok && g.isProject(found) && !declaredByInterface(found) {
			result = appendOnce(result, objectID(found))
		}
	}
	return result
}
