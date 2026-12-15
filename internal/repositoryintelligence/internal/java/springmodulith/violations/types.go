package violations

import (
	"multi_agent/internal/repositoryintelligence/internal/java/springmodulith/appmodule"
)

// Kinds of violations, the same three rules Spring Modulith verifies.
const (
	Cycle          = "cycle"           // modules depend on each other in a circle
	InternalAccess = "internal_access" // a module uses a type another module does not expose
	NotAllowed     = "not_allowed"     // a dependency missing from allowedDependencies
)

// Violation is a broken module rule.
type Violation struct {
	Kind        string
	Source      string                // module that breaks the rule; for cycles the first module of the cycle
	Target      string                // module that is used; empty for cycles
	Description string                // human readable
	References  []appmodule.Reference // where in the source it happens; empty for cycles
}
