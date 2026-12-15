package model

// The code facts are plain data: every technology describes methods,
// endpoints, traces and tests the same way.

// MaxTestLevel is how many calls deep a test is followed at most. Level 1
// is a method the test calls directly.
const MaxTestLevel = 5

// MethodRef names one method.
type MethodRef struct {
	Type   string // qualified name of the type; for a Go function, its package
	Method string
}

// Method is a method (or a function) of the production code.
type Method struct {
	Type       string // qualified name of the type; for a Go function, its package
	Name       string
	Kind       string // Java: "method" or "constructor"; Go: "method" or "function"
	Parameters string // as written, e.g. "String id, int amount"
	ReturnType string
	File       string // relative to the project root
	StartLine  int
	EndLine    int
}

// Endpoint is an HTTP endpoint and the method that handles it.
type Endpoint struct {
	HTTPMethod string // "GET", "POST", ...
	Path       string // e.g. "/api/orders/{id}"
	Type       string // qualified name of the handler's type, or its package
	Handler    string // the handler method or function
	// HTTPMethod is "GRPC" or "JSONRPC" for those kinds of endpoints.
	Parameters string
	ReturnType string
	File       string
	StartLine  int
	EndLine    int
}

// Trace is a method with what leads to it and what it leads to.
type Trace struct {
	Start   Step
	Callers []Step // Level 1 are the direct callers
	Callees []Step // Level 1 are the direct calls
}

// Step is one method (or event) in a trace.
type Step struct {
	Level     int    // distance from the start method
	Kind      string // e.g. "call", "implementation", "event", "listener", "caller"
	Type      string // qualified name of the type
	Name      string // the method; for an event, the event type
	CallLine  int    // where the call between this step and its neighbour is written
	Through   string // the interface, supertype or event a caller goes through
	Endpoint  string // set when the method handles HTTP requests, e.g. "POST /api/cart"
	File      string // empty for library and generated methods and for events
	StartLine int
	EndLine   int
}

// TypeUse says that a type uses another type: it imports it, or writes its
// name in a field, a parameter, a call or a declaration.
type TypeUse struct {
	From string // qualified name of the using type
	File string // where the first use is written
	Line int
	Test bool // the using type is a test class
}

// TestLink says that a test reaches a method.
type TestLink struct {
	Class     string // qualified name of the test class
	Method    string // the test method
	File      string
	StartLine int
	EndLine   int
	Level     int    // 1 when the test calls the method directly
	Via       string // "call" or "endpoint" (an HTTP request)
	Endpoint  string // the endpoint the request went to, when Via is "endpoint"
}
