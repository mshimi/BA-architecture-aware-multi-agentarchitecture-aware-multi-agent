package endpoints

// Kinds of endpoints.
const (
	KindHTTP    = "http"
	KindGRPC    = "grpc"
	KindJSONRPC = "jsonrpc"
)

// Endpoint is one entry point of the API and the function that handles it.
type Endpoint struct {
	Kind       string // KindHTTP, KindGRPC or KindJSONRPC
	HTTPMethod string // GET, POST, ... or ANY; "GRPC" and "JSONRPC" for the other kinds
	Path       string // "/api/users/:id", "/pkg.Service/Method", "Service.Method"
	Handler    string // flow.FuncID of the handler
	File       string // where the endpoint is registered or declared
	Line       int

	// Name is how links name a route that a test registers: the
	// production endpoint with the same handler. Empty for production
	// endpoints.
	Name string `json:",omitempty"`
}
