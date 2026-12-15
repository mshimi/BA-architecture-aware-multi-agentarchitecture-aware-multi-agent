package endpoints

import (
	"io/fs"
	"os"
	"path/filepath"
	"regexp"
	"strings"

	"multi_agent/internal/repositoryintelligence/internal/golang/flow"
	"multi_agent/internal/repositoryintelligence/internal/golang/loader"
)

// gatewayRoute is an HTTP route of grpc-gateway, declared in a .proto file:
//
//	rpc CreateAccount(CreateAccountRequest) returns (Account) {
//	    option (google.api.http).post = "/accounts";
//	}
type gatewayRoute struct {
	Service    string // full service name, e.g. "shop.v1.OrderService"
	Method     string
	HTTPMethod string
	Path       string
	File       string // the .proto file, relative to the project root
	Line       int
}

var (
	protoPackage = regexp.MustCompile(`(?m)^\s*package\s+([\w.]+)\s*;`)
	protoService = regexp.MustCompile(`\bservice\s+(\w+)\s*\{`)
	protoRPC     = regexp.MustCompile(`\brpc\s+(\w+)\s*\(`)
	protoBinding = regexp.MustCompile(`\b(get|put|post|delete|patch)\s*[:=]\s*"([^"]*)"`)
	protoField   = regexp.MustCompile(`\{(\w+)(=[^}]*)?\}`)
	protoComment = regexp.MustCompile(`(?s)//[^\n]*|/\*.*?\*/`)
)

// findGatewayRoutes reads the HTTP options of every .proto file in the
// project. Folders the go command skips (vendor, testdata, dot folders)
// are skipped here too.
func findGatewayRoutes(root string) []gatewayRoute {
	var routes []gatewayRoute
	filepath.WalkDir(root, func(path string, d fs.DirEntry, err error) error {
		if err != nil {
			return nil
		}
		name := d.Name()
		if d.IsDir() {
			if path != root && (name == "vendor" || name == "testdata" || strings.HasPrefix(name, ".")) {
				return filepath.SkipDir
			}
			return nil
		}
		if !strings.HasSuffix(name, ".proto") {
			return nil
		}
		data, err := os.ReadFile(path)
		if err != nil {
			return nil
		}
		relative, _ := filepath.Rel(root, path)
		routes = append(routes, parseProto(filepath.ToSlash(relative), string(data))...)
		return nil
	})
	return routes
}

// parseProto reads the HTTP bindings of one .proto file. Comments are
// blanked first, keeping the line numbers.
func parseProto(file, source string) []gatewayRoute {
	source = protoComment.ReplaceAllStringFunc(source, func(comment string) string {
		return blankKeepingLines(comment)
	})
	packageName := ""
	if match := protoPackage.FindStringSubmatch(source); match != nil {
		packageName = match[1] + "."
	}

	var routes []gatewayRoute
	for _, service := range protoService.FindAllStringSubmatchIndex(source, -1) {
		serviceName := source[service[2]:service[3]]
		body := blockAt(source, service[1]-1)
		bodyStart := service[1] - 1

		rpcs := protoRPC.FindAllStringSubmatchIndex(body, -1)
		for i, rpc := range rpcs {
			end := len(body)
			if i+1 < len(rpcs) {
				end = rpcs[i+1][0]
			}
			methodText := body[rpc[0]:end]
			for _, binding := range protoBinding.FindAllStringSubmatchIndex(methodText, -1) {
				offset := bodyStart + rpc[0] + binding[0]
				routes = append(routes, gatewayRoute{
					Service:    packageName + serviceName,
					Method:     body[rpc[2]:rpc[3]],
					HTTPMethod: strings.ToUpper(methodText[binding[2]:binding[3]]),
					Path:       protoField.ReplaceAllString(methodText[binding[4]:binding[5]], "{$1}"),
					File:       file,
					Line:       strings.Count(source[:offset], "\n") + 1,
				})
			}
		}
	}
	return routes
}

// blockAt returns the text between the brace at start and its partner.
func blockAt(source string, start int) string {
	depth := 0
	for i := start; i < len(source); i++ {
		switch source[i] {
		case '{':
			depth++
		case '}':
			depth--
			if depth == 0 {
				return source[start : i+1]
			}
		}
	}
	return source[start:]
}

func blankKeepingLines(text string) string {
	var builder strings.Builder
	for _, r := range text {
		if r == '\n' {
			builder.WriteRune('\n')
		} else {
			builder.WriteRune(' ')
		}
	}
	return builder.String()
}

// hasGeneratedGateway is true when the project contains grpc-gateway code,
// so the HTTP bindings of its .proto files are really served.
func hasGeneratedGateway(program *loader.Program) bool {
	for _, file := range program.Project.SourceFiles {
		if strings.HasSuffix(file, ".pb.gw.go") {
			return true
		}
	}
	return false
}

// findGateway returns the HTTP endpoints of grpc-gateway. The handler of
// each route is the implementation of its gRPC method, found through the
// gRPC services of the project.
func findGateway(graph *flow.CallGraph, services []grpcService) []Endpoint {
	program := graph.Program()
	if !hasGeneratedGateway(program) {
		return nil
	}
	interfaces := map[string]string{} // service name -> server interface
	for _, service := range services {
		interfaces[service.Name] = service.Interface
	}

	var endpoints []Endpoint
	for _, route := range findGatewayRoutes(program.Project.Root) {
		serverInterface, found := interfaces[route.Service]
		if !found {
			continue // a .proto of a library, e.g. googleapis
		}
		for _, implementation := range graph.Implementations(serverInterface + "." + route.Method) {
			endpoints = append(endpoints, Endpoint{
				Kind:       KindHTTP,
				HTTPMethod: route.HTTPMethod,
				Path:       route.Path,
				Handler:    implementation,
				File:       route.File,
				Line:       route.Line,
			})
		}
	}
	return endpoints
}
