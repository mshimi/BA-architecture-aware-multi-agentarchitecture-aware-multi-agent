package testlinks

import (
	"sort"
	"strings"

	"multi_agent/internal/repositoryintelligence/internal/golang/flow"
	"multi_agent/internal/repositoryintelligence/internal/golang/gohttp/endpoints"
	"multi_agent/internal/repositoryintelligence/internal/golang/loader"
)

// New finds the test functions and follows each one through the
// calls and requests it makes, up to maxLevel levels deep.
//
// Requests are matched with the endpoints of the program and with the
// routes the tests register on their own routers: a test that mounts
// UsersRegister on r.Group("/users") sends "/users/login", not the
// "/api/users/login" of the real server, and still reaches the handler.
func New(graph *flow.CallGraph, endpoints []endpoints.Endpoint, maxLevel int) *Index {
	index := &Index{byFunc: map[string][]Link{}, byEndpoint: map[string][]Test{}, graph: graph, maxLevel: maxLevel}
	finder := newTestFinder(graph, withTestRoutes(graph, endpoints), maxLevel, index)

	for _, id := range graph.IDs() {
		fn, _ := graph.Func(id)
		if !isTestFunc(fn) {
			continue
		}
		test := Test{Package: fn.Package, Name: fn.Name, File: fn.File, StartLine: fn.StartLine, EndLine: fn.EndLine}
		index.tests = append(index.tests, test)
		finder.follow(test, id)
	}
	for id := range index.byFunc {
		sortLinks(index.byFunc[id])
	}
	return index
}

// withTestRoutes adds the routes registered in test code to the
// endpoints. A test route keeps the name of the production endpoint with
// the same handler and method, so a link names the real endpoint. Routes
// whose handler is test code are left out: they test nothing of the
// production code.
func withTestRoutes(graph *flow.CallGraph, production []endpoints.Endpoint) []endpoints.Endpoint {
	result := append([]endpoints.Endpoint{}, production...)
	known := map[string]bool{}
	for _, endpoint := range production {
		known[endpoint.HTTPMethod+" "+endpoint.Path+" "+endpoint.Handler] = true
	}
	for _, route := range endpoints.Routes(graph, true) {
		if fn, found := graph.Func(route.Handler); !found || fn.Test || known[route.HTTPMethod+" "+route.Path+" "+route.Handler] {
			continue
		}
		route.Name = productionName(production, route)
		result = append(result, route)
	}
	return result
}

// productionName names a test route after the production endpoint with
// the same handler and method, preferring the one whose path ends like the
// route: the test route "POST /users/" is "POST /api/users/", not
// "POST /api/users".
func productionName(endpoints []endpoints.Endpoint, route endpoints.Endpoint) string {
	name := route.HTTPMethod + " " + route.Path
	found := false
	for _, endpoint := range endpoints {
		if endpoint.Handler != route.Handler || endpoint.HTTPMethod != route.HTTPMethod {
			continue
		}
		if strings.HasSuffix(endpoint.Path, route.Path) {
			return endpoint.String()
		}
		if !found {
			name = endpoint.String()
			found = true
		}
	}
	return name
}

// isTestFunc is true for func TestXxx(t *testing.T) in a test file.
func isTestFunc(fn loader.Func) bool {
	if !fn.Test || fn.Receiver != "" || fn.Lit != nil || !strings.HasPrefix(fn.Name, "Test") || fn.Name == "TestMain" {
		return false
	}
	rest := strings.TrimPrefix(fn.Name, "Test")
	if rest != "" && rest[0] >= 'a' && rest[0] <= 'z' {
		return false // Testable is no test; Test_x and TestX are
	}
	return strings.HasSuffix(fn.Params, "*testing.T")
}

// sortLinks orders the tests of a function: nearest first, then by name.
func sortLinks(links []Link) {
	sort.SliceStable(links, func(i, j int) bool {
		if links[i].Level != links[j].Level {
			return links[i].Level < links[j].Level
		}
		if links[i].Test.Package != links[j].Test.Package {
			return links[i].Test.Package < links[j].Test.Package
		}
		return links[i].Test.Name < links[j].Test.Name
	})
}
