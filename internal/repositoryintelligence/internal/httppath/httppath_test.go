package httppath

import (
	"testing"
)

func TestMatches(t *testing.T) {
	cases := []struct {
		endpointMethod, endpointPath string
		requestMethod, url           string
		want                         bool
	}{
		// Spring style
		{"POST", "/api/orders/{id}/payment", "POST", "/api/orders/42/payment", true},
		{"POST", "/api/orders/{id}/payment", "POST", "/api/orders/42/payment?x=1", true},
		{"POST", "/api/orders/{id}/payment", "", "/api/orders/42/payment", true},
		{"POST", "/api/orders/{id}/payment", "GET", "/api/orders/42/payment", false},
		{"POST", "/api/orders/{id}/payment", "POST", "/api/orders/42", false},
		{"GET", "/api/orders/{id}", "GET", "/api/orders/", true}, // "/api/orders/" + id
		// Gin and Echo style
		{"GET", "/api/profiles/:username", "GET", "/api/profiles/jake", true},
		{"GET", "/api/profiles/:username", "GET", "/api/profiles/{}", true},
		{"GET", "/files/*path", "GET", "/files/a/b.txt", true},
		{"GET", "/files/*", "GET", "/files", true},
		{"GET", "/files/*path", "GET", "/images/a.png", false},
		// Go 1.22 net/http
		{"GET", "/static/{rest...}", "GET", "/static/css/site.css", true},
		// any method
		{AnyMethod, "/rpc", "POST", "/rpc", true},
		// trailing slashes do not matter
		{"GET", "/api/articles/", "GET", "/api/articles", true},
		// a bare "/" is the root, not a prefix with an open segment
		{"GET", "/albums", "GET", "/", false},
	}
	for _, c := range cases {
		if got := Matches(c.endpointMethod, c.endpointPath, c.requestMethod, c.url); got != c.want {
			t.Errorf("Matches(%s %s, %s %s) = %v, want %v", c.endpointMethod, c.endpointPath, c.requestMethod, c.url, got, c.want)
		}
	}
}
