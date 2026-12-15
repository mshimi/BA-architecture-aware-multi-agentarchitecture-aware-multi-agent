package testlinks

import (
	"go/ast"
	"go/types"
	"strings"

	"multi_agent/internal/repositoryintelligence/internal/golang/flow"
	"multi_agent/internal/repositoryintelligence/internal/golang/gohttp/endpoints"
	"multi_agent/internal/repositoryintelligence/internal/httppath"
)

// requestFunctions are library functions that build or send an HTTP
// request in a test, with the argument positions of the method and the
// URL. -1 means the method is fixed by the function.
var requestFunctions = map[string]struct {
	method int
	url    int
	fixed  string
}{
	"net/http/httptest.NewRequest":            {method: 0, url: 1},
	"net/http/httptest.NewRequestWithContext": {method: 1, url: 2},
	"net/http.NewRequest":                     {method: 0, url: 1},
	"net/http.NewRequestWithContext":          {method: 1, url: 2},
	"net/http.Get":                            {method: -1, url: 0, fixed: "GET"},
	"net/http.Head":                           {method: -1, url: 0, fixed: "HEAD"},
	"net/http.Post":                           {method: -1, url: 0, fixed: "POST"},
	"net/http.PostForm":                       {method: -1, url: 0, fixed: "POST"},
}

// requestTargets finds the requests a function sends and returns the
// handlers of the endpoints they reach. In test code and generated code
// every request counts. In production code (an API client of the project
// that a test uses) only requests to a host the analysis does not know
// count, like the URL of a test server: a request to a fixed host such as
// https://api.github.com goes to another service.
func (f *testFinder) requestTargets(id string, bindings flow.Bindings) []reached {
	fn, found := f.graph.Func(id)
	if !found || fn.Body() == nil {
		return nil
	}
	production := !f.isPassThrough(id)
	values := f.graph.Values()
	var result []reached

	ast.Inspect(fn.Body(), func(node ast.Node) bool {
		call, ok := node.(*ast.CallExpr)
		if !ok {
			return true
		}
		selector, ok := call.Fun.(*ast.SelectorExpr)
		if !ok {
			return true
		}

		// HTTP: httptest.NewRequest("POST", "/api/orders", body), http.Get(url).
		if packageIdent, ok := selector.X.(*ast.Ident); ok {
			if name, ok := fn.Pkg.Info.Uses[packageIdent].(*types.PkgName); ok {
				if request, known := requestFunctions[name.Imported().Path()+"."+selector.Sel.Name]; known && request.url < len(call.Args) {
					methods := []string{request.fixed}
					if request.method >= 0 && request.method < len(call.Args) {
						methods = values.StringsIn(fn.Pkg, call.Args[request.method], bindings)
					}
					for _, url := range values.StringsIn(fn.Pkg, call.Args[request.url], bindings) {
						if production && !unknownHost(url) {
							continue
						}
						for _, method := range methods {
							result = append(result, f.matchHTTP(method, requestPath(url))...)
						}
					}
					return true
				}
			}
		}

		// An HTTP client of a library: client.Post(url), resty R().Get(url),
		// gorequest Post(url). The first argument must look like a URL, and
		// the method must not be one of the project (those are walked).
		if method, isVerb := endpoints.RouteMethods[selector.Sel.Name]; isVerb && method != httppath.AnyMethod && len(call.Args) >= 1 && !production {
			if _, isProject := fn.Pkg.Info.Selections[selector]; !isProject {
				for _, url := range values.StringsIn(fn.Pkg, call.Args[0], bindings) {
					if looksLikeURL(url) {
						result = append(result, f.matchHTTP(method, requestPath(url))...)
					}
				}
			}
		}

		// gRPC: cc.Invoke(ctx, "/pkg.Service/Method", ...), as generated clients do.
		if (selector.Sel.Name == "Invoke" || selector.Sel.Name == "NewStream") && len(call.Args) >= 2 && !production {
			argument := call.Args[1]
			if selector.Sel.Name == "NewStream" && len(call.Args) >= 3 {
				argument = call.Args[2]
			}
			for _, method := range values.StringsIn(fn.Pkg, argument, bindings) {
				result = append(result, f.matchExact(endpoints.KindGRPC, method)...)
			}
		}

		// JSON-RPC: client.Call("Service.Method", args, &reply).
		if selector.Sel.Name == "Call" && len(call.Args) == 3 && !production {
			for _, method := range values.StringsIn(fn.Pkg, call.Args[0], bindings) {
				result = append(result, f.matchExact(endpoints.KindJSONRPC, method)...)
			}
		}
		return true
	})
	return result
}

// matchHTTP returns the handlers of the HTTP endpoints a request reaches.
func (f *testFinder) matchHTTP(method, url string) []reached {
	var result []reached
	for _, endpoint := range f.endpoints {
		if endpoint.Kind == endpoints.KindHTTP && httppath.Matches(endpoint.HTTPMethod, endpoint.Path, method, url) {
			result = append(result, reached{id: endpoint.Handler, via: ViaEndpoint, endpoint: endpoint.String()})
		}
	}
	return result
}

// matchExact returns the handlers of the gRPC or JSON-RPC endpoints with
// exactly this path.
func (f *testFinder) matchExact(kind, endpointPath string) []reached {
	var result []reached
	for _, endpoint := range f.endpoints {
		if endpoint.Kind == kind && endpoint.Path == endpointPath {
			result = append(result, reached{id: endpoint.Handler, via: ViaEndpoint, endpoint: endpoint.String()})
		}
	}
	return result
}

// unknownHost is true for a URL whose host the analysis cannot know:
// "{}/api/x", "http://{}/api/x" (a test server), or a path alone.
func unknownHost(url string) bool {
	if strings.HasPrefix(url, "/") || strings.HasPrefix(url, flow.Unknown) {
		return true
	}
	_, after, found := strings.Cut(url, "://")
	return found && strings.HasPrefix(after, flow.Unknown)
}

// looksLikeURL is true for "/api/x", "http://host/api/x" and "{}/api/x".
func looksLikeURL(url string) bool {
	return strings.HasPrefix(url, "/") || strings.Contains(url, "://") || strings.HasPrefix(url, flow.Unknown+"/")
}

// requestPath removes the scheme and host of a URL:
// "http://localhost:8080/api/x" and server.URL + "/api/x" ("{}/api/x")
// give "/api/x".
func requestPath(url string) string {
	if _, after, found := strings.Cut(url, "://"); found {
		if slash := strings.Index(after, "/"); slash != -1 {
			return after[slash:]
		}
		return "/"
	}
	if strings.HasPrefix(url, flow.Unknown+"/") {
		return strings.TrimPrefix(url, flow.Unknown)
	}
	return url
}
