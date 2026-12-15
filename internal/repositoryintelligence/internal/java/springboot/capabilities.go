package springboot

import (
	"multi_agent/internal/repositoryintelligence/internal/model"
)

// Capabilities: a monolith has no modules, so none of the module
// capabilities apply. The code facts are available.
func (a *Analyzer) Capabilities() model.Capabilities {
	return model.Capabilities{Endpoints: true, Traces: true, Tests: true}
}
