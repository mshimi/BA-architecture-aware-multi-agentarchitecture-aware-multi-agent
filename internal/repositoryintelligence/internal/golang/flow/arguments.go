package flow

import (
	"go/ast"
	"go/types"

	"multi_agent/internal/repositoryintelligence/internal/golang/loader"
)

// addArgumentsTo flows the arguments of a call into the parameters of a
// project function or function literal.
func (v *Values) addArgumentsTo(pkg *loader.Package, target string, call *ast.CallExpr) {
	fn, found := v.graph.funcs[target]
	if !found {
		return
	}
	if fn.Object != nil {
		v.addArguments(pkg, fn.Object, call)
		return
	}
	if fn.Lit == nil {
		return
	}
	signature, ok := fn.Pkg.Info.TypeOf(fn.Lit).(*types.Signature)
	if !ok {
		return
	}
	for i := 0; i < signature.Params().Len() && i < len(call.Args); i++ {
		v.add(signature.Params().At(i), Source{Expr: call.Args[i], Pkg: pkg})
	}
}

// indexStructLiteral flows the values of T{f: e} into the fields.
func (v *Values) indexStructLiteral(pkg *loader.Package, literal *ast.CompositeLit) {
	info := pkg.Info
	typ := info.TypeOf(literal)
	if typ == nil {
		return
	}
	if pointer, ok := typ.(*types.Pointer); ok {
		typ = pointer.Elem()
	}
	structType, ok := typ.Underlying().(*types.Struct)
	if !ok {
		return
	}
	for i, element := range literal.Elts {
		if pair, ok := element.(*ast.KeyValueExpr); ok {
			if key, ok := pair.Key.(*ast.Ident); ok {
				v.add(info.Uses[key], Source{Expr: pair.Value, Pkg: pkg})
			}
			continue
		}
		if i < structType.NumFields() {
			v.add(structType.Field(i), Source{Expr: element, Pkg: pkg})
		}
	}
}

// indexCall flows arguments into parameters, and a converted value into
// the receivers of a function type's methods.
func (v *Values) indexCall(pkg *loader.Package, call *ast.CallExpr) {
	info := pkg.Info
	fun := unwrapCallee(call.Fun)

	// A conversion to a named function type: HandlerFunc(fn).
	if typeAndValue, found := info.Types[fun]; found && typeAndValue.IsType() {
		if named, ok := typeAndValue.Type.(*types.Named); ok && len(call.Args) == 1 {
			for i := 0; i < named.NumMethods(); i++ {
				signature := named.Method(i).Type().(*types.Signature)
				if signature.Recv() != nil {
					v.add(signature.Recv(), Source{Expr: call.Args[0], Pkg: pkg})
				}
			}
		}
		return
	}

	object := usedFunc(info, fun)
	if object == nil || !v.graph.isProject(object) {
		return
	}
	v.addArguments(pkg, object, call)

	// A call of an interface method reaches the implementations too.
	for _, implementation := range v.graph.Implementations(objectID(object)) {
		if fn, found := v.graph.funcs[implementation]; found && fn.Object != nil {
			v.addArguments(pkg, fn.Object, call)
		}
	}
}

// addArguments flows the arguments of a call into the parameters of a
// function. Extra arguments of a variadic function all flow into the last
// parameter.
func (v *Values) addArguments(pkg *loader.Package, object *types.Func, call *ast.CallExpr) {
	signature, ok := object.Type().(*types.Signature)
	if !ok || signature.Params().Len() == 0 {
		return
	}
	params := signature.Params()
	for i, argument := range call.Args {
		index := i
		if index >= params.Len() {
			if !signature.Variadic() {
				break
			}
			index = params.Len() - 1
		}
		source := Source{Expr: argument, Pkg: pkg}
		if signature.Variadic() && index == params.Len()-1 && !call.Ellipsis.IsValid() {
			// f(a, b) for f(xs ...T): a and b are items of xs.
			source.Item = true
		}
		v.add(params.At(index), source)
	}
}
