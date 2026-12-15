package endpoints

import (
	"go/ast"
	"go/types"

	"multi_agent/internal/repositoryintelligence/internal/golang/flow"
)

// netRPCPath is the import path of net/rpc, the base of most JSON-RPC
// servers in Go.
const netRPCPath = "net/rpc"

// findJSONRPC finds services registered with net/rpc:
// server.RegisterName("Orders", srv) or rpc.Register(srv). Every exported
// method of the form Method(args T, reply *R) error is an endpoint
// "Orders.Method".
func findJSONRPC(graph *flow.CallGraph) []Endpoint {
	var endpoints []Endpoint
	for _, id := range graph.IDs() {
		fn, _ := graph.Func(id)
		if fn.Test || fn.Body() == nil || fn.Pkg.Info == nil || !importsPath(fn, netRPCPath) {
			continue
		}
		ast.Inspect(fn.Body(), func(node ast.Node) bool {
			call, ok := node.(*ast.CallExpr)
			if !ok {
				return true
			}
			selector, ok := call.Fun.(*ast.SelectorExpr)
			if !ok {
				return true
			}
			var names []string
			var receiver ast.Expr
			switch {
			case selector.Sel.Name == "RegisterName" && len(call.Args) == 2:
				names = graph.Values().StringsOf(fn.Pkg, call.Args[0])
				receiver = call.Args[1]
			case selector.Sel.Name == "Register" && len(call.Args) == 1:
				receiver = call.Args[0]
			default:
				return true
			}
			typ := fn.Pkg.Info.TypeOf(receiver)
			named := flow.NamedType(typ)
			if named == nil {
				return true
			}
			if len(names) == 0 {
				names = []string{named.Obj().Name()}
			}
			file, line := graph.Program().Position(call.Pos())
			for _, method := range rpcMethods(typ) {
				for _, name := range names {
					endpoints = append(endpoints, Endpoint{
						Kind:       KindJSONRPC,
						HTTPMethod: "JSONRPC",
						Path:       name + "." + method.Name(),
						Handler:    flow.ObjectID(method),
						File:       file,
						Line:       line,
					})
				}
			}
			return true
		})
	}
	return endpoints
}

// rpcMethods returns the methods net/rpc serves: exported, two parameters
// with a pointer as the second, and only an error as the result.
func rpcMethods(typ types.Type) []*types.Func {
	var result []*types.Func
	methods := types.NewMethodSet(typ)
	for i := 0; i < methods.Len(); i++ {
		method, ok := methods.At(i).Obj().(*types.Func)
		if !ok || !method.Exported() {
			continue
		}
		signature := method.Type().(*types.Signature)
		if signature.Params().Len() != 2 || signature.Results().Len() != 1 {
			continue
		}
		if _, isPointer := signature.Params().At(1).Type().(*types.Pointer); !isPointer {
			continue
		}
		result = append(result, method)
	}
	return result
}
