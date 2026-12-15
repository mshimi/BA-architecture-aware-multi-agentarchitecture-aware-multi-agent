package testlinks

// Test names one test method.
type Test struct {
	Class     string // qualified name of the test class
	Method    string
	File      string
	StartLine int
	EndLine   int
}

// Link says that a test reaches a production method.
type Link struct {
	Test Test

	// Level is how far the method is from the test: 1 when the test calls
	// it directly (or, through an HTTP request, when it is the endpoint's
	// handler), 2 one call deeper, and so on.
	Level int

	// Via is "call" when the test reaches the method through Java calls,
	// "endpoint" when it sends an HTTP request that leads to it.
	Via string

	// Endpoint is the endpoint the request went to, when Via is "endpoint".
	Endpoint string
}

// Ways a test reaches a method.
const (
	ViaCall     = "call"
	ViaEndpoint = "endpoint"
)

// Index knows, for every production method, the tests that reach it.
type Index struct {
	tests    []Test
	byMethod map[string][]Link // "Type.method" -> tests, nearest first
}
