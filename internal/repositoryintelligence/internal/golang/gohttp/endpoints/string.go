package endpoints

// String names an endpoint: "POST /api/users".
func (e Endpoint) String() string {
	if e.Name != "" {
		return e.Name
	}
	return e.HTTPMethod + " " + e.Path
}
