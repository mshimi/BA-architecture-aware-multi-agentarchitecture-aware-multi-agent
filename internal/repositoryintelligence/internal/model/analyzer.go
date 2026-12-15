package model

import (
	"context"
)

// Analyzer handles projects of one specific technology.
// There is one implementation per supported technology. The engine picks
// the first analyzer whose Supports returns true.
type Analyzer interface {
	// Name identifies the technology, e.g. "java-spring-modulith".
	Name() string

	// Supports reports whether this analyzer can handle the project.
	Supports(ctx context.Context, projectPath string) (bool, error)

	// Capabilities says which kinds of knowledge this analyzer can deliver.
	Capabilities() Capabilities

	// Analyze extracts the knowledge of the whole project.
	Analyze(ctx context.Context, projectPath string) (Knowledge, error)

	// Verify reruns the technology's architecture verification and
	// returns the current violations. Technologies without verification
	// return an empty list.
	Verify(ctx context.Context, projectPath string) ([]Violation, error)
}

// Capabilities lists what an analyzer can deliver. A false flag means
// "not supported by this technology", as opposed to an empty result,
// which means "supported but nothing found".
type Capabilities struct {
	Modules      bool
	Dependencies bool
	ExposedTypes bool
	Violations   bool
	Endpoints    bool
	Traces       bool
	Tests        bool
}

// Knowledge is everything an analyzer extracted from a project.
type Knowledge interface {
	// Modules returns all application modules.
	Modules() []Module

	// Violations returns the architecture violations found during analysis.
	Violations() []Violation

	// Warnings explains anything that makes the result less complete than
	// it looks, e.g. a project setting that switches module checks off.
	Warnings() []string

	// Methods returns every method of the production code.
	Methods() []Method

	// FindMethods finds the methods matching a name like "OrderService.pay"
	// or a fully qualified "com.shop.OrderService.pay". Several can match.
	FindMethods(name string) []MethodRef

	// Endpoints returns every HTTP endpoint.
	Endpoints() []Endpoint

	// Trace follows a method up to its callers and down to its callees,
	// the given number of levels in each direction.
	Trace(method MethodRef, callers, callees int) Trace

	// TestsFor returns the tests that reach a method, nearest first, up to
	// MaxTestLevel levels away.
	TestsFor(method MethodRef) ([]TestLink, error)
}

// TypeUsers is a Knowledge that also knows which types use a type. It is
// optional: the engine asks for it with a type assertion, so technologies
// that cannot answer it (so far Go) need not implement it.
type TypeUsers interface {
	// FindTypes finds the project types matching a simple name like
	// "ProductApi", a partly qualified one like "catalog.ProductApi", or a
	// qualified one. Several can match.
	FindTypes(name string) []string

	// UsersOf returns the types that use a type, the tests included: one
	// TypeUse per using type, where its first use is written.
	UsersOf(typeName string) ([]TypeUse, error)
}

// Module is an application module: a named part of the code base with
// its own boundary.
type Module interface {
	// Name is the module identifier, e.g. "order".
	Name() string

	// BasePackage is the root package or directory of the module.
	BasePackage() string

	// Open says whether the module exposes everything and is left out of
	// the cycle detection (Spring Modulith's ApplicationModule.Type.OPEN).
	Open() bool

	// Dependencies returns the modules this module depends on.
	Dependencies() []Dependency

	// ExposedTypes returns the fully qualified types other modules may use.
	ExposedTypes() []string
}

// Dependency is a dependency from one module to another.
type Dependency interface {
	// Target is the name of the module depended on.
	Target() string

	// Kinds describes how the target is used, e.g. "uses", "listens_to_event".
	Kinds() []string
}

// Violation is a rule of the module architecture that the code breaks.
type Violation interface {
	// Kind names the broken rule, e.g. "cycle".
	Kind() string

	// Source is the module that breaks the rule.
	Source() string

	// Target is the module that is used; empty when the rule has none.
	Target() string

	// Message is the human readable description from the verification.
	Message() string
}
