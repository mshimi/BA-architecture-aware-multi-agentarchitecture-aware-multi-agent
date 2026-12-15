package endpoints

import (
	"testing"
)

func TestRequestMatches(t *testing.T) {
	endpoint := Endpoint{HTTPMethod: "POST", Path: "/api/orders/{id}/payment"}
	cases := []struct {
		method, url string
		want        bool
	}{
		{"POST", "/api/orders/{id}/payment", true},
		{"POST", "/api/orders/42/payment", true},
		{"POST", "/api/orders/42/payment?x=1", true},
		{"", "/api/orders/42/payment", true},
		{"GET", "/api/orders/42/payment", false},
		{"POST", "/api/orders/42", false},
		{"POST", "/api/orders/42/refund", false},
	}
	for _, c := range cases {
		if got := Matches(endpoint, c.method, c.url); got != c.want {
			t.Errorf("requestMatches(%s %s) = %v, want %v", c.method, c.url, got, c.want)
		}
	}
	// "/api/orders/" + id: the missing last segment is left open.
	if !Matches(Endpoint{HTTPMethod: "GET", Path: "/api/orders/{id}"}, "GET", "/api/orders/") {
		t.Error("a URL ending in / should leave the last segment open")
	}
}
