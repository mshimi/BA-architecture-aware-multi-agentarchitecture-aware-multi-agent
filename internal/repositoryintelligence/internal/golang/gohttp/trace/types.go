package trace

import (
	"multi_agent/internal/repositoryintelligence/internal/golang/flow"
	"multi_agent/internal/repositoryintelligence/internal/golang/loader"
)

// Options control how far a trace goes in each direction.
type Options struct {
	Callers int // levels up; 0 for none
	Callees int // levels down; 0 for none
}

// Trace is a function with what leads to it and what it leads to.
type Trace struct {
	Start   Step
	Callers []Step // depth first; Level 1 are the direct callers
	Callees []Step // depth first, in source order; Level 1 are the direct calls
}

// Step is one function in a trace.
type Step struct {
	Level    int
	Kind     string // see the Step constants
	Type     string // the owner: "pkg.Type" for a method, "pkg" for a function
	Name     string // the function; for a library call the function of the library
	CallLine int    // where the call is written (in the step above for a callee, in this step for a caller)
	Through  string // for a caller: the interface it calls the function through
	Endpoint string // set when the function handles requests, e.g. "POST /api/users/login"

	File      string // empty for library functions
	StartLine int
	EndLine   int
}

// Kinds of trace steps; the same words as for Java where they mean the
// same.
const (
	StepStart          = "start"          // the function the trace starts at
	StepCall           = "call"           // a project function or method that is called
	StepImplementation = "implementation" // the implementation of an interface method that was called
	StepDynamic        = "dynamic"        // a function called through a function value (callback, field, parameter)
	StepGenerated      = "generated"      // a function in generated code (gRPC stubs, sqlc, mocks)
	StepLibrary        = "library"        // a function of another module; not followed
	StepCaller         = "caller"         // a function that calls the step below it
)

// Tracer traces the functions of one program. Build it once and use it
// for many traces.
type Tracer struct {
	graph     *flow.CallGraph
	callers   map[string][]callerRef // FuncID -> who calls it
	endpoints map[string]string      // FuncID -> "POST /api/x"
	types     map[string]loader.TypeDecl
}

type callerRef struct {
	id      string
	line    int
	through string // the interface the call is written against
}
