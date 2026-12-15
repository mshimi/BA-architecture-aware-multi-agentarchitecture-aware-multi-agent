package flow

import (
	"go/ast"
	"go/types"

	"multi_agent/internal/repositoryintelligence/internal/golang/loader"
)

// Kinds of calls.
const (
	CallStatic    = "static"    // a project function or a method on a concrete type
	CallInterface = "interface" // a method of a project interface: the implementation is chosen at run time
	CallLibrary   = "library"   // a function of another module, e.g. "golang.org/x/crypto/bcrypt.GenerateFromPassword"
	CallValue     = "value"     // a project function used as a value, e.g. a handler given to a router
	CallDynamic   = "dynamic"   // a call of a function-typed variable, resolved through the values that flow into it
)

// Call is one call written in a function body. Calls inside function
// literals (closures) belong to the function that contains them.
type Call struct {
	Kind   string
	Target string // a FuncID; for a library call "importpath.Name"
	Line   int
	Node   *ast.CallExpr // the call; nil for a CallValue

	// Targets are the implementations a call of a generic interface
	// reaches with its type arguments: h.Handle(ctx, cmd) on a
	// CommandHandler[CancelTraining] reaches only the handlers of
	// CancelTraining. Empty for other calls; see CallGraph.ImplementationsOf.
	Targets []string
}

// CallGraph knows who calls whom in a project, with exact types from
// go/types for the project's own code.
type CallGraph struct {
	program *loader.Program
	funcs   map[string]loader.Func // FuncID -> function
	ids     []string               // all FuncIDs, sorted
	calls   map[string][]Call      // FuncID -> calls in its body, in source order

	values *Values // what flows into which variable

	concrete []loader.TypeDecl // the project's non-interface types, mocks left out

	// implementations maps an interface method ("pkg.Repository.Save") to
	// the project methods that implement it, mocks left out. Every method
	// of a project interface has an entry, maybe an empty one.
	implementations map[string][]string
}

// Source is an expression whose value can flow into a variable.
type Source struct {
	Expr ast.Expr
	Pkg  *loader.Package // the package the expression is written in

	// RangeOver is true when the variable gets one element of the
	// expression's value, as in "for _, f := range fns".
	RangeOver bool

	// Item is true when the expression is one item of the variable's
	// value: the argument a in f(a, b) for f(xs ...T).
	Item bool

	// Bindings are the parameter values of the call the expression is
	// written in, when it is known (see Bindings).
	Bindings Bindings

	// Default is true for a value given only when the variable is nil:
	// if r == nil { r = chi.NewRouter() }.
	Default bool
}

// Bindings give the parameters of one call of a function the arguments of
// that call. They make a value flow follow one path: a test helper
// send(method, path) called with "/a" in one test and "/b" in another
// gets "/a" when the first test is followed.
type Bindings map[types.Object][]Source

// Values knows, for every variable of the project (parameters, fields,
// local and package variables), the expressions whose value can flow into
// it:
//
//   - the arguments at every call of a function flow into its parameters
//     (for an interface method also into the implementations' parameters);
//   - the right side of an assignment or declaration flows into the left;
//   - a struct literal T{f: e} flows e into the field f;
//   - a conversion T(e) to a function type flows e into the receiver of
//     T's methods;
//   - "for _, x := range xs" flows the elements of xs into x.
//
// It also knows the expressions every function returns. The index is not
// sensitive to order or paths; it lists everything that can flow.
type Values struct {
	graph   *CallGraph
	sources map[types.Object][]Source
	returns map[string][]Source // FuncID -> expressions of its first result

	// closures maps a function literal to the function it is written in.
	closures map[*ast.FuncLit]string
}
