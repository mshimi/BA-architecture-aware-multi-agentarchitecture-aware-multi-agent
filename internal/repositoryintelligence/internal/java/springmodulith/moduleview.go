package springmodulith

import (
	"multi_agent/internal/repositoryintelligence/internal/java/springmodulith/appmodule"
	"multi_agent/internal/repositoryintelligence/internal/model"
)

// moduleView shows a Module through the model.Module interface.
type moduleView struct {
	module appmodule.Module
}

func (v moduleView) Name() string { return v.module.Name }

func (v moduleView) BasePackage() string { return v.module.BasePackage }

func (v moduleView) Open() bool { return v.module.Open }

func (v moduleView) ExposedTypes() []string { return v.module.ExposedTypes }

func (v moduleView) Dependencies() []model.Dependency {
	var result []model.Dependency
	for _, dependency := range v.module.Dependencies {
		result = append(result, dependencyView{dependency: dependency})
	}
	return result
}
