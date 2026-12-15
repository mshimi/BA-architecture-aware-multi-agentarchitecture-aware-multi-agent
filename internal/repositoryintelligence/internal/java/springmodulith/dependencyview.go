package springmodulith

import (
	"multi_agent/internal/repositoryintelligence/internal/java/springmodulith/appmodule"
)

// dependencyView shows a Dependency through the model.Dependency interface.
type dependencyView struct {
	dependency appmodule.Dependency
}

func (v dependencyView) Target() string { return v.dependency.Target }

// Kinds says how the target is used: uses_component, event_listener,
// entity or default, as Spring Modulith tells it.
func (v dependencyView) Kinds() []string { return v.dependency.Kinds }
