package flow

import (
	"go/types"
)

// NamedType returns the named type behind T or *T.
func NamedType(typ types.Type) *types.Named {
	if pointer, ok := typ.(*types.Pointer); ok {
		typ = pointer.Elem()
	}
	named, _ := typ.(*types.Named)
	return named
}
