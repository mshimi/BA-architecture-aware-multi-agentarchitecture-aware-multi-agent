package repositoryintelligence

import (
	"context"
)

// RepositoryIntelligence is the only interface other packages should use.
// It collects the smaller interfaces below. A caller that needs just one
// part can accept the smaller interface instead.
//
// The interface speaks only in repository concepts. Which language or
// framework the project uses is an internal detail of this package.
//
// The TaskContext for an agent is built on this interface by the package
// taskcontext. A Validator is not defined yet.
type RepositoryIntelligence interface {
	Lifecycle
	Query
}

// Lifecycle manages the stored knowledge about the project. The CLI calls
// Initialize once; the tools that change files call FilesChanged, and
// every question that must see the changes calls Synchronize first. The
// methods are safe for concurrent use.
type Lifecycle interface {
	// Initialize analyzes the whole project for the first time:
	// detect the project's technology, run the matching analyzer,
	// store everything.
	Initialize(ctx context.Context) (InitResult, error)

	// FilesChanged says that source files changed since the last analysis
	// (a tool wrote, moved or deleted one). The knowledge is stale until
	// Synchronize ran, and Status says so.
	FilesChanged()

	// Synchronize brings the knowledge up to date: when files changed
	// since the last analysis, it analyzes the project again; otherwise it
	// returns the current snapshot.
	Synchronize(ctx context.Context) (SyncResult, error)

	// Status reports whether the knowledge is ready, stale or blocked.
	Status(ctx context.Context) (Status, error)
}

// Query answers questions about the analyzed project. Every question takes
// a Filter that makes the answer smaller: an empty Filter returns
// everything. Call Initialize first.
//
// A target names one method, as "OrderService.pay", as the fully
// qualified "com.shop.OrderService.pay", or as an endpoint "POST /api/orders".
type Query interface {
	// Modules returns the application modules.
	// Scope: Module, Package, Type (the module that holds the type).
	Modules(ctx context.Context, filter Filter) (Result[Module], error)

	// Violations returns the broken architecture rules.
	// Scope: Module (as source or target). Kinds: the rule, e.g. "cycle".
	Violations(ctx context.Context, filter Filter) (Result[Violation], error)

	// Methods returns the methods of the production code.
	// Kinds: "method", "constructor".
	Methods(ctx context.Context, filter Filter) (Result[Method], error)

	// Endpoints returns the HTTP endpoints. Kinds: the HTTP method, e.g. "POST".
	Endpoints(ctx context.Context, filter Filter) (Result[Endpoint], error)

	// Trace follows a target up to its callers and down to its callees,
	// the given number of levels. Kinds: the step kind, e.g. "call".
	// Limit and MaxTokens drop the deepest levels first.
	Trace(ctx context.Context, target string, callers, callees int, filter Filter) (TraceResult, error)

	// Tests returns the tests that reach a target, nearest first.
	// Scope applies to the test classes. Kinds: "call", "endpoint".
	// Depth: the farthest level.
	Tests(ctx context.Context, target string, filter Filter) (Result[Test], error)
}
