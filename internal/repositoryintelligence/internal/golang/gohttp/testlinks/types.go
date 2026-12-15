package testlinks

import (
	"multi_agent/internal/repositoryintelligence/internal/golang/flow"
)

// Test names one test function.
type Test struct {
	Package   string // import path of the test package
	Name      string // e.g. "TestCreateOrder"
	File      string
	StartLine int
	EndLine   int
}

// Link says that a test reaches a production function.
type Link struct {
	Test Test

	// Level is how far the function is from the test: 1 when the test
	// calls it directly (or, through a request, when it is the endpoint's
	// handler), 2 one call deeper, and so on.
	Level int

	Via      string // ViaCall or ViaEndpoint
	Endpoint string // the endpoint the request went to, when Via is ViaEndpoint
}

// Ways a test reaches a function.
const (
	ViaCall     = "call"
	ViaEndpoint = "endpoint"
)

// Index knows, for every production function, the tests that reach it.
type Index struct {
	tests      []Test
	byFunc     map[string][]Link // FuncID -> tests, nearest first
	byEndpoint map[string][]Test // "POST /api/x" -> tests that send a request to it
	graph      *flow.CallGraph
	maxLevel   int
}
