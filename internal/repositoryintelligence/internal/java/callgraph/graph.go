package callgraph

import (
	"sort"
	"sync"

	"multi_agent/internal/repositoryintelligence/internal/java/syntax"
)

// CallGraph resolves the calls written in method bodies to the project
// methods they reach. It works on any Java project.
//
// A call is resolved through what the source shows: the own class, a
// parameter, a local or pattern variable, a field (also of a superclass or
// an enclosing class) or record component, or a class name (static call).
// For "var x = f()", call chains (a().b()) and lambda parameters, the type
// is inferred from declared return types, Optional and list elements,
// stream steps and the functional parameters of project methods; what
// cannot be inferred stays unresolved.
type CallGraph struct {
	types map[string]typeEntry // qualified name -> type and its file
	known map[string]bool      // every project type, for name resolution

	// subtypes maps a type to the project types that extend or implement
	// it: an interface to its implementations, a class to its subclasses.
	subtypes map[string][]string

	// lambdaTypes remembers the type found for each lambda parameter, and
	// inferred and written the types of call chains, so long chains and
	// lambdas inside lambdas are not worked out again and again.
	lambdaTypes map[string]string
	lambdaMutex sync.Mutex
	inferred    map[string]string
	written     map[string][2]string
	memoMutex   sync.Mutex
}

// typeEntry is a type together with the file it is declared in, which
// holds the imports needed to resolve the names it uses.
type typeEntry struct {
	typ  syntax.Type
	file syntax.File
}

// MethodCall is one step from a method to the method it calls.
type MethodCall struct {
	Type   string // qualified name of the called type
	Method string // name of the called method
	Line   int    // where the call is written in the calling method

	// Declared is false when no project source declares the method, e.g.
	// OrderRepository.save() inherited from Spring Data's JpaRepository.
	Declared bool

	// StartLine picks the overload when the call decides it: execute(cmd)
	// with a ConfirmBookingUseCase.Command reaches only the execute that
	// takes one. 0 when the overload is not known.
	StartLine int
}

// New prepares the call graph for a project's parsed files.
func New(files []syntax.File) *CallGraph {
	g := &CallGraph{
		types:       map[string]typeEntry{},
		known:       map[string]bool{},
		subtypes:    map[string][]string{},
		lambdaTypes: map[string]string{},
		inferred:    map[string]string{},
		written:     map[string][2]string{},
	}
	for _, file := range files {
		for _, typ := range file.Types {
			g.types[typ.QualifiedName] = typeEntry{typ: typ, file: file}
			g.known[typ.QualifiedName] = true
		}
	}

	for name, entry := range g.types {
		var supertypes []string
		supertypes = append(supertypes, entry.typ.Extends...)
		supertypes = append(supertypes, entry.typ.Implements...)
		for _, supertype := range supertypes {
			if resolved := g.ResolveType(name, supertype); resolved != "" {
				g.subtypes[resolved] = append(g.subtypes[resolved], name)
			}
		}
	}
	for name := range g.subtypes {
		sort.Strings(g.subtypes[name])
	}
	return g
}
