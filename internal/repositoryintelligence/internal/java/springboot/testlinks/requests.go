package testlinks

import (
	"strings"

	"multi_agent/internal/repositoryintelligence/internal/java/springboot/endpoints"
	"multi_agent/internal/repositoryintelligence/internal/java/syntax"
)

// requestMethods are calls that send an HTTP request in a test, with the
// HTTP method they send. "" means any method (the method is given apart).
//
//	MockMvc / WebTestClient:  post("/api/cart"), uri("/api/cart")
//	TestRestTemplate:         postForEntity("/api/cart", ...)
var requestMethods = map[string]string{
	"get": "GET", "getForObject": "GET", "getForEntity": "GET",
	"post": "POST", "postForObject": "POST", "postForEntity": "POST", "postForLocation": "POST",
	"put":    "PUT",
	"delete": "DELETE",
	"patch":  "PATCH", "patchForObject": "PATCH",
	"request": "", "uri": "", "exchange": "",
}

// requestsIn finds the HTTP requests a piece of test code sends and returns
// the handlers of the endpoints they reach.
func (f *testFinder) requestsIn(context *callContext, level int) []reached {
	var result []reached
	for _, call := range context.method.Calls {
		httpMethod, isRequest := requestMethods[call.Name]
		if !isRequest || call.Kind != syntax.CallMethod || len(call.Arguments) == 0 {
			continue
		}
		for _, url := range f.valuesOf(context, call.Arguments[0], 0) {
			if !strings.HasPrefix(url, "/") {
				continue
			}
			for _, endpoint := range f.endpoints {
				if endpoints.Matches(endpoint, httpMethod, url) {
					result = append(result, reached{
						typeName: endpoint.Controller, method: endpoint.Handler, level: level,
						via: ViaEndpoint, endpoint: endpoint.HTTPMethod + " " + endpoint.Path,
					})
				}
			}
		}
	}
	return result
}
