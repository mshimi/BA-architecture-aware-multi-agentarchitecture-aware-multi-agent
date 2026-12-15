package flow

import (
	"go/types"
)

// Implements is true when a type or a pointer to it has every method of
// the interface.
//
// go/types answers yes for a type it could not check, so that one error
// does not cause many: "type Logger lib.Logger" would implement every
// interface, because lib is a placeholder. Here the type must be known and
// every method of the interface must really be found on it.
func Implements(typ types.Type, iface *types.Interface) bool {
	if iface.Empty() || typ.Underlying() == types.Typ[types.Invalid] {
		return false // every type implements interface{}; that says nothing
	}
	if !types.Implements(typ, iface) && !types.Implements(types.NewPointer(typ), iface) {
		return false
	}
	for i := 0; i < iface.NumMethods(); i++ {
		object, _, _ := types.LookupFieldOrMethod(typ, true, iface.Method(i).Pkg(), iface.Method(i).Name())
		if _, isFunc := object.(*types.Func); !isFunc {
			return false
		}
	}
	return true
}
