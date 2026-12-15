package trace

import (
	"multi_agent/internal/repositoryintelligence/internal/java/callgraph"
	"multi_agent/internal/repositoryintelligence/internal/java/springboot/events"
)

// Options control how far a trace goes in each direction.
type Options struct {
	// Callers is the number of levels up: the methods that call the start
	// method, then the methods that call those, and so on. 0 for none.
	Callers int

	// Callees is the number of levels down: the methods the start method
	// calls, then what those call, and so on. 0 for none.
	Callees int
}

// Trace is a method with what leads to it and what it leads to.
type Trace struct {
	Start   Step
	Callers []Step // depth first; Level 1 are the direct callers
	Callees []Step // depth first, in source order; Level 1 are the direct calls
}

// Step is one method (or event) in a trace.
type Step struct {
	// Level is the distance from the start method: 1 for a direct caller or
	// a direct call. Steps that only resolve a call (an implementation of
	// an interface method, a listener of an event) share the level of the
	// call they resolve.
	Level int
	Kind  string // see the Step constants
	Type  string // qualified name of the type
	Name  string // the method; for an event step, the event type as written

	// CallLine is where the call is written. For a callee: the line in the
	// step above it. For a caller: the line in this method where it calls
	// the step below it.
	CallLine int

	// Through is set for a caller that calls the method through another
	// type: an interface or supertype it implements, or, for a publisher,
	// the published event type.
	Through string

	// Endpoint is set when the method handles HTTP requests, e.g. "POST /api/cart".
	Endpoint string

	// Where the method is declared. Empty File for library and generated
	// methods and for events.
	File      string
	StartLine int
	EndLine   int
}

// Kinds of trace steps.
const (
	StepStart          = "start"          // the method the trace starts at
	StepCall           = "call"           // a project method that is called
	StepLibrary        = "library"        // a method inherited from a library type, e.g. JpaRepository.save
	StepGenerated      = "generated"      // a method the compiler or Lombok writes: record accessors, getters
	StepImplementation = "implementation" // the implementation of an interface method that was called
	StepEvent          = "event"          // an event that is published
	StepListener       = "listener"       // a method that handles that event
	StepCaller         = "caller"         // a method that calls the step below it
	StepPublisher      = "publisher"      // a method that publishes the event the step below it handles
	StepFramework      = "framework"      // the framework calls the step below it, e.g. for @Scheduled
)

// Tracer traces methods of one project. Build it once and use it for many
// traces: it indexes who calls whom when it is created.
type Tracer struct {
	graph      *callgraph.CallGraph
	listeners  map[string][]events.MethodRef // event type -> methods that handle it
	callers    map[string][]events.MethodRef // "Type.method" -> methods that call it
	publishers map[string][]events.MethodRef // event type -> methods that publish it
	endpoints  map[string]string             // "Type.method" -> "POST /api/cart"
}
