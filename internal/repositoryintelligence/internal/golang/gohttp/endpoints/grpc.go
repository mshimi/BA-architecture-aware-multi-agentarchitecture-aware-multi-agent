package endpoints

import (
	"go/ast"
	"go/token"
	"go/types"
	"strings"

	"multi_agent/internal/repositoryintelligence/internal/golang/flow"
	"multi_agent/internal/repositoryintelligence/internal/golang/loader"
)

// grpcPath is the import path of gRPC for Go.
const grpcPath = "google.golang.org/grpc"

// grpcService is a gRPC service as its generated code describes it.
type grpcService struct {
	Name      string   // full name, e.g. "shop.v1.OrderService"
	Interface string   // qualified name of the server interface, e.g. "github.com/shop/api.OrderServiceServer"
	Methods   []string // unary and streaming methods
	File      string
	Lines     map[string]int // method -> line of its description
}

// findGRPCServices reads the grpc.ServiceDesc variables that protoc writes
// into the generated code:
//
//	var OrderService_ServiceDesc = grpc.ServiceDesc{
//		ServiceName: "shop.v1.OrderService",
//		HandlerType: (*OrderServiceServer)(nil),
//		Methods:     []grpc.MethodDesc{{MethodName: "Pay", ...}},
//		Streams:     []grpc.StreamDesc{{StreamName: "Watch", ...}},
//	}
func findGRPCServices(graph *flow.CallGraph) []grpcService {
	program := graph.Program()
	var services []grpcService
	for _, pkg := range program.Packages {
		for _, file := range pkg.Files {
			if file.Test {
				continue
			}
			for _, decl := range file.Syntax.Decls {
				general, ok := decl.(*ast.GenDecl)
				if !ok || general.Tok != token.VAR {
					continue
				}
				for _, spec := range general.Specs {
					for _, value := range spec.(*ast.ValueSpec).Values {
						literal, ok := value.(*ast.CompositeLit)
						if ok && isLibraryType(pkg, literal.Type, grpcPath, "ServiceDesc") {
							if service, ok := readServiceDesc(graph, pkg, literal); ok {
								services = append(services, service)
							}
						}
					}
				}
			}
		}
	}
	return services
}

// readServiceDesc reads one grpc.ServiceDesc literal.
func readServiceDesc(graph *flow.CallGraph, pkg *loader.Package, literal *ast.CompositeLit) (grpcService, bool) {
	file, _ := graph.Program().Position(literal.Pos())
	service := grpcService{File: file, Lines: map[string]int{}}
	for _, element := range literal.Elts {
		pair, ok := element.(*ast.KeyValueExpr)
		if !ok {
			continue
		}
		key, _ := pair.Key.(*ast.Ident)
		if key == nil {
			continue
		}
		switch key.Name {
		case "ServiceName":
			service.Name = graph.Values().StringsOf(pkg, pair.Value)[0]
		case "HandlerType":
			service.Interface = handlerInterface(pkg, pair.Value)
		case "Methods", "Streams":
			field := "MethodName"
			if key.Name == "Streams" {
				field = "StreamName"
			}
			for _, name := range namesInDescs(graph, pkg, pair.Value, field) {
				service.Methods = append(service.Methods, name.value)
				service.Lines[name.value] = name.line
			}
		}
	}
	return service, service.Name != "" && service.Interface != ""
}

type namedLine struct {
	value string
	line  int
}

// namesInDescs reads MethodName (or StreamName) from []grpc.MethodDesc{...}.
func namesInDescs(graph *flow.CallGraph, pkg *loader.Package, expression ast.Expr, field string) []namedLine {
	list, ok := expression.(*ast.CompositeLit)
	if !ok {
		return nil
	}
	var names []namedLine
	for _, element := range list.Elts {
		desc, ok := element.(*ast.CompositeLit)
		if !ok {
			continue
		}
		for _, inner := range desc.Elts {
			pair, ok := inner.(*ast.KeyValueExpr)
			if !ok {
				continue
			}
			if key, ok := pair.Key.(*ast.Ident); ok && key.Name == field {
				_, line := graph.Program().Position(pair.Pos())
				names = append(names, namedLine{value: graph.Values().StringsOf(pkg, pair.Value)[0], line: line})
			}
		}
	}
	return names
}

// handlerInterface reads (*OrderServiceServer)(nil) and returns the
// qualified name of the interface.
func handlerInterface(pkg *loader.Package, expression ast.Expr) string {
	call, ok := expression.(*ast.CallExpr)
	if !ok {
		return ""
	}
	inner := call.Fun
	for {
		switch e := inner.(type) {
		case *ast.ParenExpr:
			inner = e.X
			continue
		case *ast.StarExpr:
			inner = e.X
			continue
		}
		break
	}
	ident, ok := inner.(*ast.Ident)
	if !ok {
		return ""
	}
	if name, ok := pkg.Types.Scope().Lookup(ident.Name).(*types.TypeName); ok {
		return pkg.Path + "." + name.Name()
	}
	return ""
}

// findGRPC returns one endpoint for every method of every gRPC service and
// every project implementation of it. A service whose server interface
// has no implementation in the project is left out.
func findGRPC(graph *flow.CallGraph, services []grpcService) []Endpoint {
	var endpoints []Endpoint
	for _, service := range services {
		for _, method := range service.Methods {
			for _, implementation := range graph.Implementations(service.Interface + "." + method) {
				endpoints = append(endpoints, Endpoint{
					Kind:       KindGRPC,
					HTTPMethod: "GRPC",
					Path:       "/" + service.Name + "/" + method,
					Handler:    implementation,
					File:       service.File,
					Line:       service.Lines[method],
				})
			}
		}
	}
	return endpoints
}

// isLibraryType is true when a type expression names a type of a library
// package: grpc.ServiceDesc. The package is a placeholder, so the name is
// read from the syntax.
func isLibraryType(pkg *loader.Package, expression ast.Expr, importPath, name string) bool {
	selector, ok := expression.(*ast.SelectorExpr)
	if !ok || selector.Sel.Name != name {
		return false
	}
	ident, ok := selector.X.(*ast.Ident)
	if !ok {
		return false
	}
	imported, ok := pkg.Info.Uses[ident].(*types.PkgName)
	return ok && strings.TrimSuffix(imported.Imported().Path(), "/") == importPath
}
