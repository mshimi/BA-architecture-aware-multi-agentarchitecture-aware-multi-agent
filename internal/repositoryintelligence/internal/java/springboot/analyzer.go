package springboot

import (
	"multi_agent/internal/repositoryintelligence/internal/model"
)

// Compile-time checks.
var (
	_ model.Analyzer  = (*Analyzer)(nil)
	_ model.Knowledge = knowledgeResult{}
)

// monolithWarning explains why a project with Spring Modulith on its
// dependency list is analyzed as a monolith.
const monolithWarning = "the project depends on Spring Modulith, but defines no application modules, " +
	"so it is analyzed as a Spring Boot monolith"

// Analyzer handles any Spring Boot project as one monolith. It reads the
// code facts (types, endpoints, type references) but no module structure,
// so there are no module rules to break.
//
// It is the fallback for analyzers that know modules, such as
// springmodulith, and must be registered after them.
type Analyzer struct{}

// New creates the analyzer.
func New() *Analyzer {
	return &Analyzer{}
}
