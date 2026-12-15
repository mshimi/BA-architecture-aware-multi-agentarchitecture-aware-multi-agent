package endpoints

import (
	"multi_agent/internal/repositoryintelligence/internal/httppath"
	"multi_agent/internal/repositoryintelligence/internal/java/springboot/properties"
)

// Matches compares a URL from a test with an endpoint:
// "/api/orders/{id}/payment" matches "/api/orders/{id}/payment" and
// "/api/orders/42/payment"; a URL ending in "/" ("/api/orders/" + id) leaves
// the last segment open.
func Matches(endpoint Endpoint, httpMethod, url string) bool {
	if httppath.Matches(endpoint.HTTPMethod, endpoint.Path, httpMethod, url) {
		return true
	}
	// A test may give the placeholders of the path its own values.
	return endpoint.Pattern != "" && httppath.Matches(endpoint.HTTPMethod, properties.PlaceholderPattern(endpoint.Pattern), httpMethod, url)
}
