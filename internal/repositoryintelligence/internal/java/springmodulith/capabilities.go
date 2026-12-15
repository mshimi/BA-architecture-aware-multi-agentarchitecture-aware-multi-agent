package springmodulith

import (
	"multi_agent/internal/repositoryintelligence/internal/model"
)

// Capabilities: Spring Modulith delivers the module architecture and its
// verification, plus the code facts of a Spring Boot application.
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
