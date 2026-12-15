package violations

import (
	"multi_agent/internal/repositoryintelligence/internal/golang/gomodules/discovery"
)

// Kinds of violations; the same words as for Spring Modulith.
const (
	Cycle          = "cycle"           // modules depend on each other in a circle
	InternalAccess = "internal_access" // a module imports the internal/ packages of another
)

// Violation is a broken module rule.
type Violation struct {
	Kind        string
	Source      string                // the module that breaks the rule; for a cycle the first module of it
	Target      string                // the module that is used; empty for a cycle
	Description string                // human readable
	References  []discovery.Reference // where it happens; empty for a cycle
}
