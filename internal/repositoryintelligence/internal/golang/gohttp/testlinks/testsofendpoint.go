package testlinks

// TestsOfEndpoint returns the tests that send a request to an endpoint,
// named like "POST /api/users".
func (x *Index) TestsOfEndpoint(endpoint string) []Test {
	return x.byEndpoint[endpoint]
}
