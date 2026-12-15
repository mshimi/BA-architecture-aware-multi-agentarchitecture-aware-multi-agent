package gomodules

import (
	"multi_agent/internal/repositoryintelligence/internal/golang/gomodules/discovery"
)

type dependencyView struct{ dependency discovery.Dependency }

func (v dependencyView) Target() string { return v.dependency.Target }

func (v dependencyView) Kinds() []string { return []string{"imports"} }
