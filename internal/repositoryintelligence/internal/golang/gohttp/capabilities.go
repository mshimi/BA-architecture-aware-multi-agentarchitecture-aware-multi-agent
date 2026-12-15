package gohttp

import (
	"multi_agent/internal/repositoryintelligence/internal/model"
)

// Capabilities: a monolith has no modules; the code facts are available.
func (a *Analyzer) Capabilities() model.Capabilities {
	return model.Capabilities{Endpoints: true, Traces: true, Tests: true}
}
