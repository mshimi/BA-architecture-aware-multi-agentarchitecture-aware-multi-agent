package httppath

import (
	"strings"
)

// AnyMethod is the HTTP method of an endpoint that accepts every method.
const AnyMethod = "ANY"

// Matches reports whether a request (method and URL) reaches an endpoint
// (method and path). An empty request method matches every endpoint
// method.
//
//	Matches("POST", "/api/orders/{id}/payment", "POST", "/api/orders/42/payment") == true
//	Matches("GET", "/users/:name", "GET", "/users/{}") == true
//	Matches("GET", "/files/*path", "GET", "/files/a/b.txt") == true
func Matches(endpointMethod, endpointPath, requestMethod, url string) bool {
	if requestMethod != "" && endpointMethod != AnyMethod && endpointMethod != requestMethod {
		return false
	}
	url, _, _ = strings.Cut(url, "?")

	want := Segments(endpointPath)
	got := Segments(url)
	for i := range got {
		if strings.Contains(got[i], "{}") {
			got[i] = "{}" // e.g. "{}" from an id, or "v{}" from "v" + version
		}
	}
	if strings.HasSuffix(url, "/") && len(got) > 0 && len(got) == len(want)-1 {
		got = append(got, "{}") // "/api/orders/" + id: the value is added after the string
	}

	for i := range want {
		if isCatchAll(want[i]) {
			return len(got) >= i // the rest of the URL, maybe empty
		}
		if i >= len(got) {
			return false
		}
		if IsVariable(want[i]) || IsVariable(got[i]) {
			continue
		}
		if want[i] != got[i] {
			return false
		}
	}
	return len(want) == len(got)
}

// isCatchAll is true for a segment that takes the rest of the path: *,
// *path (Gin, Echo) or {path...} (Go 1.22).
func isCatchAll(segment string) bool {
	return strings.HasPrefix(segment, "*") || (strings.HasPrefix(segment, "{") && strings.HasSuffix(segment, "...}"))
}
