package gomodules

import (
	"multi_agent/internal/repositoryintelligence/internal/model"
)

// Capabilities: modules with their dependencies, exposed types and rules,
// plus the code facts.
func (a *Analyzer) Capabilities() model.Capabilities {
	return model.Capabilities{
		Modules:      true,
		Dependencies: true,
		ExposedTypes: true,
		Violations:   true,
		Endpoints:    true,
		Traces:       true,
		Tests:        true,
	}
}
