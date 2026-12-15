package flow

import (
	"go/types"
)

// ObjectID names a function object of the type checker the same way as
// FuncID; empty for a method of an unnamed interface.
func ObjectID(object *types.Func) string {
	return objectID(object)
}

// objectID names a function object the same way as FuncID. Methods of
// generic types use their generic origin.
func objectID(object *types.Func) string {
	object = object.Origin()
	if object.Pkg() == nil {
		return ""
	}
	signature, ok := object.Type().(*types.Signature)
	if !ok || signature.Recv() == nil {
		return object.Pkg().Path() + "." + object.Name()
	}
	receiver := signature.Recv().Type()
	if pointer, ok := receiver.(*types.Pointer); ok {
		receiver = pointer.Elem()
	}
	named, ok := receiver.(*types.Named)
	if !ok {
		return "" // a method of an unnamed interface
	}
	return object.Pkg().Path() + "." + named.Obj().Name() + "." + object.Name()
}
