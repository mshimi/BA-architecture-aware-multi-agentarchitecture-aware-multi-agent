package endpoints

// Endpoint is one HTTP endpoint of a Spring MVC controller.
type Endpoint struct {
	HTTPMethod string // GET, POST, PUT, DELETE, PATCH, or ANY when not restricted
	Path       string // class path + method path, e.g. "/api/orders/{id}"
	Controller string // qualified name of the controller class
	Handler    string // name of the handler method
	ReturnType string // as written, e.g. "ResponseEntity<OrderDto>"
	Parameters string // raw parameter list, e.g. "@PathVariable UUID id"
	File       string
	StartLine  int
	EndLine    int

	// Pattern is the path as written when it holds ${...} placeholders;
	// Path then has their values (see Resolve).
	Pattern string `json:",omitempty"`
}
