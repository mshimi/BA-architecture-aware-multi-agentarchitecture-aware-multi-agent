package endpoints

import (
	"sort"

	"multi_agent/internal/repositoryintelligence/internal/golang/flow"
)

// Find returns every endpoint of a program, sorted by path and
// method:
//
//   - HTTP routes registered on a router (gin, echo, chi, gorilla, net/http);
//   - gRPC methods, from the generated grpc.ServiceDesc;
//   - HTTP routes of grpc-gateway, from the .proto files;
//   - JSON-RPC methods registered with net/rpc.
//
// A route whose path is not known at all ("/{}") is left out: generated
// gateway code registers its routes with patterns built at run time, and
// they are read from the .proto files instead.
func Find(graph *flow.CallGraph) []Endpoint {
	var endpoints []Endpoint
	for _, route := range Routes(graph, false) {
		if route.Path != "/"+flow.Unknown {
			endpoints = append(endpoints, route)
		}
	}
	services := findGRPCServices(graph)
	endpoints = append(endpoints, findGRPC(graph, services)...)
	endpoints = append(endpoints, findGateway(graph, services)...)
	endpoints = append(endpoints, findJSONRPC(graph)...)
	sort.SliceStable(endpoints, func(i, j int) bool {
		if endpoints[i].Path != endpoints[j].Path {
			return endpoints[i].Path < endpoints[j].Path
		}
		return endpoints[i].HTTPMethod < endpoints[j].HTTPMethod
	})
	return endpoints
}
