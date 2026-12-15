package gomodules

import (
	"multi_agent/internal/repositoryintelligence/internal/golang/gomodules/discovery"
	"multi_agent/internal/repositoryintelligence/internal/model"
)

type moduleView struct{ module discovery.Module }

func (v moduleView) Name() string { return v.module.Name }

func (v moduleView) BasePackage() string { return v.module.BasePackage }

// Open is always false: Go modules have no open module.
func (v moduleView) Open() bool { return false }

func (v moduleView) ExposedTypes() []string { return v.module.ExposedTypes }

func (v moduleView) Dependencies() []model.Dependency {
	var result []model.Dependency
	for _, dependency := range v.module.Dependencies {
		result = append(result, dependencyView{dependency: dependency})
	}
	return result
}
